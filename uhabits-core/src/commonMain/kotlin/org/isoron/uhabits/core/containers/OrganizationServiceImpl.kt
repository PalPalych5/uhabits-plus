/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.containers

class OrganizationServiceImpl(
    private val store: OrganizationStore,
    private val unitOfWork: UnitOfWork,
    override val containerQueries: ContainerQueries,
    override val placementQueries: HabitPlacementQueries,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val habitIdentityLookup: HabitIdentityLookup,
) : OrganizationService {

    override fun currentRevision(): OrganizationRevision = store.readState().currentRevision

    // ========================================================================
    // Create Container
    // ========================================================================

    override fun create(request: CreateContainer): OrganizationResult<Container> {
        val nameValidation = TreePolicy.validateName(request.name)
        if (nameValidation is OrganizationResult.Failure) {
            return nameValidation
        }
        val trimmedName = nameValidation.getOrThrow()

        val canonicalPayload = TreePolicy.payloadForCreate(request)
        return executeMutation(
            request.expectedRevision, request.opUuid, canonicalPayload,
            replay = { tx, change ->
                val existing = if (request.explicitId != null) {
                    tx.getContainer(request.explicitId, includeDeleted = true)
                } else {
                    // The new container precedes every sibling shifted by this creation.
                    tx.getAllContainers(includeDeleted = true)
                        .mapNotNull { container ->
                            tx.getContainerHistoryAtRevision(container.id, change.revision)
                                ?.takeIf { it.revision == change.revision && it.parentId == request.parentId }
                                ?.let { container to it.siblingOrder }
                        }
                        .minByOrNull { it.second }?.first
                }
                if (existing != null) OrganizationResult.Success(existing)
                else OrganizationResult.Failure(OrganizationError.StorageError("Idempotent container not found"))
            },
        ) { tx, newRevision ->
            val targetId = request.explicitId ?: ContainerId(idGenerator.nextId())
            if (request.parentId != null) {
                val parent = tx.getContainer(request.parentId)
                    ?: return@executeMutation OrganizationResult.Failure(
                        OrganizationError.ContainerNotFound(request.parentId)
                    )
                if (parent.deletedAt != null) {
                    return@executeMutation OrganizationResult.Failure(
                        OrganizationError.TargetParentDeleted(request.parentId)
                    )
                }
                if (TreePolicy.isEffectivelyArchived(request.parentId) { tx.getContainer(it) }) {
                    return@executeMutation OrganizationResult.Failure(
                        OrganizationError.TargetParentArchived(request.parentId)
                    )
                }
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = request.opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "CREATE_CONTAINER",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            val siblings = tx.getAllContainers(includeDeleted = false)
                .filter { it.parentId == request.parentId }
                .sortedWith(compareBy({ it.siblingOrder }, { it.id.value }))
                .toMutableList()

            val finalOrder: Int
            if (request.siblingOrder == null || request.siblingOrder >= siblings.size) {
                finalOrder = siblings.size
            } else {
                val insertIndex = request.siblingOrder.coerceAtLeast(0)
                finalOrder = insertIndex
                for (i in insertIndex until siblings.size) {
                    val shifted = siblings[i].copy(
                        siblingOrder = i + 1,
                        updatedAt = nowMillis,
                        revision = newRevision,
                    )
                    tx.saveContainer(shifted)
                    tx.recordContainerHistory(shifted, newRevision)
                }
            }

            val container = Container(
                id = targetId,
                parentId = request.parentId,
                name = trimmedName,
                color = request.color,
                icon = request.icon,
                siblingOrder = finalOrder,
                isArchived = false,
                createdAt = nowMillis,
                updatedAt = nowMillis,
                deletedAt = null,
                revision = newRevision,
            )

            tx.saveContainer(container)
            tx.recordContainerHistory(container, newRevision)
            tx.updateState(newRevision)

            OrganizationResult.Success(container)
        }
    }

    // ========================================================================
    // Edit Container
    // ========================================================================

    override fun edit(request: EditContainer): OrganizationResult<Container> {
        val nameValidation = TreePolicy.validateName(request.name)
        if (nameValidation is OrganizationResult.Failure) {
            return nameValidation
        }
        val trimmedName = nameValidation.getOrThrow()

        val canonicalPayload = TreePolicy.payloadForEdit(request)
        return executeMutation(
            request.expectedRevision, request.opUuid, canonicalPayload,
            replay = { tx, _ ->
                val existing = tx.getContainer(request.id)
                if (existing != null) OrganizationResult.Success(existing)
                else OrganizationResult.Failure(OrganizationError.ContainerNotFound(request.id))
            },
        ) { tx, newRevision ->
            val existing = tx.getContainer(request.id)
                ?: return@executeMutation OrganizationResult.Failure(
                    OrganizationError.ContainerNotFound(request.id)
                )

            if (existing.deletedAt != null) {
                return@executeMutation OrganizationResult.Failure(
                    OrganizationError.ContainerAlreadyDeleted(request.id)
                )
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = request.opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "EDIT_CONTAINER",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            val updated = existing.copy(
                name = trimmedName,
                color = request.color,
                icon = request.icon,
                updatedAt = nowMillis,
                revision = newRevision,
            )

            tx.saveContainer(updated)
            tx.recordContainerHistory(updated, newRevision)
            tx.updateState(newRevision)

            OrganizationResult.Success(updated)
        }
    }

    // ========================================================================
    // Move Container
    // ========================================================================

    override fun move(request: MoveContainer): OrganizationResult<Unit> {
        val canonicalPayload = TreePolicy.payloadForMove(request)
        return executeMutation(
            request.expectedRevision, request.opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            val moveError = TreePolicy.validateMove(
                id = request.id,
                newParentId = request.newParentId,
                getContainer = { tx.getContainer(it) },
                getChildren = { pid -> tx.getAllContainers().filter { it.parentId == pid && it.deletedAt == null } },
            )
            if (moveError != null) {
                return@executeMutation OrganizationResult.Failure(moveError)
            }

            val node = tx.getContainer(request.id)!!
            val oldParentId = node.parentId
            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = request.opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "MOVE_CONTAINER",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            if (oldParentId == request.newParentId) {
                // Reorder within the same parent
                val siblings = tx.getAllContainers(includeDeleted = false)
                    .filter { it.parentId == oldParentId }
                    .sortedWith(compareBy({ it.siblingOrder }, { it.id.value }))
                    .toMutableList()

                val currentIndex = siblings.indexOfFirst { it.id == request.id }
                if (currentIndex >= 0) {
                    siblings.removeAt(currentIndex)
                    val targetIndex = (request.newSiblingOrder ?: siblings.size).coerceIn(0, siblings.size)
                    siblings.add(targetIndex, node)

                    for ((idx, sibling) in siblings.withIndex()) {
                        val reordered = sibling.copy(
                            siblingOrder = idx,
                            updatedAt = nowMillis,
                            revision = newRevision,
                        )
                        tx.saveContainer(reordered)
                        tx.recordContainerHistory(reordered, newRevision)
                    }
                }
            } else {
                // Dense renumber remaining in old parent
                val oldSiblings = tx.getAllContainers(includeDeleted = false)
                    .filter { it.parentId == oldParentId && it.id != request.id }
                    .sortedWith(compareBy({ it.siblingOrder }, { it.id.value }))

                for ((idx, sibling) in oldSiblings.withIndex()) {
                    if (sibling.siblingOrder != idx) {
                        val renumbered = sibling.copy(
                            siblingOrder = idx,
                            updatedAt = nowMillis,
                            revision = newRevision,
                        )
                        tx.saveContainer(renumbered)
                        tx.recordContainerHistory(renumbered, newRevision)
                    }
                }

                // Dense insert into new parent
                val newSiblings = tx.getAllContainers(includeDeleted = false)
                    .filter { it.parentId == request.newParentId && it.id != request.id }
                    .sortedWith(compareBy({ it.siblingOrder }, { it.id.value }))
                    .toMutableList()

                val targetIndex = (request.newSiblingOrder ?: newSiblings.size).coerceIn(0, newSiblings.size)
                newSiblings.add(targetIndex, node)

                for ((idx, sibling) in newSiblings.withIndex()) {
                    val updated = sibling.copy(
                        parentId = request.newParentId,
                        siblingOrder = idx,
                        updatedAt = nowMillis,
                        revision = newRevision,
                    )
                    tx.saveContainer(updated)
                    tx.recordContainerHistory(updated, newRevision)
                }
            }

            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    // ========================================================================
    // Reorder Containers
    // ========================================================================

    override fun reorder(request: ReorderContainers): OrganizationResult<Unit> {
        val canonicalPayload = TreePolicy.payloadForReorder(request)
        return executeMutation(
            request.expectedRevision, request.opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            val siblings = tx.getAllContainers(includeDeleted = false)
                .filter { it.parentId == request.parentId }

            val siblingIds = siblings.map { it.id }.toSet()
            val requestedIds = request.orderedIds.toSet()

            if (request.orderedIds.size != siblings.size || siblingIds != requestedIds) {
                return@executeMutation OrganizationResult.Failure(
                    OrganizationError.InvalidReorderList(
                        "Ordered IDs must exactly match existing active sibling containers"
                    )
                )
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = request.opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "REORDER_CONTAINERS",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            val siblingsById = siblings.associateBy { it.id }
            for ((index, id) in request.orderedIds.withIndex()) {
                val container = siblingsById[id]!!
                val reordered = container.copy(
                    siblingOrder = index,
                    updatedAt = nowMillis,
                    revision = newRevision,
                )
                tx.saveContainer(reordered)
                tx.recordContainerHistory(reordered, newRevision)
            }

            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    // ========================================================================
    // Place Habit
    // ========================================================================

    override fun placeHabit(request: PlaceHabit): OrganizationResult<Unit> {
        if (!habitIdentityLookup.habitExists(request.habit)) {
            return OrganizationResult.Failure(OrganizationError.HabitNotFound(request.habit))
        }

        val canonicalPayload = TreePolicy.payloadForPlaceHabit(request)
        return executeMutation(
            request.expectedRevision, request.opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            if (request.targetContainerId != null) {
                val targetContainer = tx.getContainer(request.targetContainerId)
                    ?: return@executeMutation OrganizationResult.Failure(
                        OrganizationError.ContainerNotFound(request.targetContainerId)
                    )
                if (targetContainer.deletedAt != null) {
                    return@executeMutation OrganizationResult.Failure(
                        OrganizationError.TargetContainerDeleted(request.targetContainerId)
                    )
                }
                if (TreePolicy.isEffectivelyArchived(request.targetContainerId) { tx.getContainer(it) }) {
                    return@executeMutation OrganizationResult.Failure(
                        OrganizationError.TargetContainerArchived(request.targetContainerId)
                    )
                }
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = request.opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "PLACE_HABIT",
                    origin = request.origin.name,
                    commandPayload = canonicalPayload,
                )
            )

            val oldPlacement = tx.getHabitPlacement(request.habit)
            val oldContainerId = oldPlacement?.containerId

            if (oldContainerId != null && oldContainerId != request.targetContainerId) {
                // Dense renumber remaining habits in old container
                val remainingInOld = tx.getAllHabitPlacements()
                    .filter { it.containerId == oldContainerId && it.habit != request.habit }
                    .sortedWith(compareBy({ it.localOrder }, { it.habit.uuid }))

                for ((idx, placement) in remainingInOld.withIndex()) {
                    if (placement.localOrder != idx) {
                        val renumbered = placement.copy(
                            localOrder = idx,
                            revision = newRevision,
                        )
                        tx.saveHabitPlacement(renumbered)
                        tx.recordHabitPlacementHistory(renumbered, newRevision)
                    }
                }
            }

            // Dense insertion in target container (or unassigned list)
            val targetHabits = tx.getAllHabitPlacements()
                .filter { it.containerId == request.targetContainerId && it.habit != request.habit }
                .sortedWith(compareBy({ it.localOrder }, { it.habit.uuid }))
                .toMutableList()

            val newOrder = (request.localOrder ?: targetHabits.size).coerceIn(0, targetHabits.size)
            val newPlacement = HabitPlacement(
                habit = request.habit,
                containerId = request.targetContainerId,
                localOrder = newOrder,
                origin = request.origin,
                revision = newRevision,
            )
            targetHabits.add(newOrder, newPlacement)

            for ((idx, placement) in targetHabits.withIndex()) {
                val updated = placement.copy(localOrder = idx, revision = newRevision)
                tx.saveHabitPlacement(updated)
                tx.recordHabitPlacementHistory(updated, newRevision)
            }

            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    // ========================================================================
    // Reorder Placed Habits
    // ========================================================================

    override fun reorderHabits(request: ReorderPlacedHabits): OrganizationResult<Unit> {
        val canonicalPayload = TreePolicy.payloadForReorderHabits(request)
        return executeMutation(
            request.expectedRevision, request.opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            val currentPlacements = tx.getAllHabitPlacements()
                .filter { it.containerId == request.containerId }

            val currentHabits = currentPlacements.map { it.habit }.toSet()
            val requestedHabits = request.orderedHabits.toSet()

            if (request.orderedHabits.size != currentPlacements.size || currentHabits != requestedHabits) {
                return@executeMutation OrganizationResult.Failure(
                    OrganizationError.InvalidReorderList(
                        "Ordered habits must exactly match current placed habits in container"
                    )
                )
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = request.opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "REORDER_HABITS",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            val placementsByHabit = currentPlacements.associateBy { it.habit }
            for ((index, habitRef) in request.orderedHabits.withIndex()) {
                val placement = placementsByHabit[habitRef]!!
                val reordered = placement.copy(
                    localOrder = index,
                    revision = newRevision,
                )
                tx.saveHabitPlacement(reordered)
                tx.recordHabitPlacementHistory(reordered, newRevision)
            }

            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    // ========================================================================
    // Archive / Unarchive / Delete
    // ========================================================================

    override fun archive(request: ArchiveContainer): OrganizationResult<Unit> =
        archive(request.id, request.expectedRevision, request.opUuid)

    override fun archive(
        id: ContainerId,
        expectedRevision: OrganizationRevision,
        opUuid: String?,
    ): OrganizationResult<Unit> {
        val canonicalPayload = TreePolicy.payloadForArchive(id)
        return executeMutation(
            expectedRevision, opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            val existing = tx.getContainer(id)
                ?: return@executeMutation OrganizationResult.Failure(
                    OrganizationError.ContainerNotFound(id)
                )

            if (existing.deletedAt != null) {
                return@executeMutation OrganizationResult.Failure(
                    OrganizationError.ContainerAlreadyDeleted(id)
                )
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "ARCHIVE_CONTAINER",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            val updated = existing.copy(
                isArchived = true,
                updatedAt = nowMillis,
                revision = newRevision,
            )

            tx.saveContainer(updated)
            tx.recordContainerHistory(updated, newRevision)
            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    override fun unarchive(request: UnarchiveContainer): OrganizationResult<Unit> =
        unarchive(request.id, request.expectedRevision, request.opUuid)

    override fun unarchive(
        id: ContainerId,
        expectedRevision: OrganizationRevision,
        opUuid: String?,
    ): OrganizationResult<Unit> {
        val canonicalPayload = TreePolicy.payloadForUnarchive(id)
        return executeMutation(
            expectedRevision, opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            val existing = tx.getContainer(id)
                ?: return@executeMutation OrganizationResult.Failure(
                    OrganizationError.ContainerNotFound(id)
                )

            if (existing.deletedAt != null) {
                return@executeMutation OrganizationResult.Failure(
                    OrganizationError.ContainerAlreadyDeleted(id)
                )
            }

            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "UNARCHIVE_CONTAINER",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            val updated = existing.copy(
                isArchived = false,
                updatedAt = nowMillis,
                revision = newRevision,
            )

            tx.saveContainer(updated)
            tx.recordContainerHistory(updated, newRevision)
            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    override fun deleteEmpty(request: DeleteEmptyContainer): OrganizationResult<Unit> =
        deleteEmpty(request.id, request.expectedRevision, request.opUuid)

    override fun deleteEmpty(
        id: ContainerId,
        expectedRevision: OrganizationRevision,
        opUuid: String?,
    ): OrganizationResult<Unit> {
        val canonicalPayload = TreePolicy.payloadForDeleteEmpty(id)
        return executeMutation(
            expectedRevision, opUuid, canonicalPayload,
            replay = { _, _ -> OrganizationResult.Success(Unit) },
        ) { tx, newRevision ->
            val deleteError = TreePolicy.validateDeleteEmpty(
                id = id,
                getContainer = { tx.getContainer(it) },
                getChildren = { pid, inc ->
                    tx.getAllContainers(includeDeleted = false).filter { it.parentId == pid && (inc || !it.isArchived) }
                },
                getPlacedHabits = { cid ->
                    tx.getAllHabitPlacements().filter { it.containerId == cid }.map { it.habit }
                },
            )
            if (deleteError != null) {
                return@executeMutation OrganizationResult.Failure(deleteError)
            }

            val existing = tx.getContainer(id)!!
            val parentId = existing.parentId
            val nowMillis = clock.nowMillis()

            tx.recordChange(
                OrganizationChangeRecord(
                    revision = newRevision,
                    opUuid = opUuid ?: idGenerator.nextId(),
                    recordedAt = nowMillis,
                    operationType = "DELETE_EMPTY_CONTAINER",
                    origin = "USER_CHANGE",
                    commandPayload = canonicalPayload,
                )
            )

            // Dense renumber remaining siblings in parent
            val remainingSiblings = tx.getAllContainers(includeDeleted = false)
                .filter { it.parentId == parentId && it.id != id }
                .sortedWith(compareBy({ it.siblingOrder }, { it.id.value }))

            for ((idx, sibling) in remainingSiblings.withIndex()) {
                if (sibling.siblingOrder != idx) {
                    val renumbered = sibling.copy(
                        siblingOrder = idx,
                        updatedAt = nowMillis,
                        revision = newRevision,
                    )
                    tx.saveContainer(renumbered)
                    tx.recordContainerHistory(renumbered, newRevision)
                }
            }

            val deleted = existing.copy(
                deletedAt = nowMillis,
                updatedAt = nowMillis,
                revision = newRevision,
            )

            tx.saveContainer(deleted)
            tx.recordContainerHistory(deleted, newRevision)
            tx.updateState(newRevision)

            OrganizationResult.Success(Unit)
        }
    }

    private fun <T> executeMutation(
        expectedRevision: OrganizationRevision?,
        opUuid: String?,
        payload: String,
        replay: (OrganizationTransaction, OrganizationChangeRecord) -> OrganizationResult<T>,
        mutate: (OrganizationTransaction, OrganizationRevision) -> OrganizationResult<T>,
    ): OrganizationResult<T> {
        // Read-only preflight outcomes must not roll back a caller's outer transaction.
        var preflight: OrganizationResult<T>? = null
        return unitOfWork.executeInTransaction { tx ->
            val revision = tx.readState().currentRevision
            if (expectedRevision != null && expectedRevision != revision) {
                preflight = OrganizationResult.Failure(OrganizationError.StaleRevision(expectedRevision, revision))
                return@executeInTransaction null
            }
            val existing = opUuid?.let(tx::getChangeByOpUuid)
            if (existing != null) {
                preflight = if (existing.commandPayload == payload) {
                    replay(tx, existing)
                } else {
                    OrganizationResult.Failure(OrganizationError.OperationPayloadMismatch(existing.opUuid))
                }
                return@executeInTransaction null
            }
            mutate(tx, OrganizationRevision(revision.value + 1))
        } ?: checkNotNull(preflight)
    }
}
