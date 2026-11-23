package org.isoron.uhabits.activities.habits.edit

import org.isoron.uhabits.core.containers.facade.OrganizationalItem
import org.isoron.uhabits.core.models.HabitBlock
import org.isoron.uhabits.core.models.PaletteColor

internal object HabitColorDefaults {
    val appDefault = PaletteColor(18)

    fun forBlock(blockId: Long?, blocks: List<HabitBlock>): PaletteColor =
        blocks.firstOrNull { it.id == blockId }?.color ?: appDefault

    fun afterBlockChange(
        currentColor: PaletteColor,
        newBlockId: Long?,
        hasIndividualColor: Boolean,
        blocks: List<HabitBlock>
    ): PaletteColor = if (hasIndividualColor) currentColor else forBlock(newBlockId, blocks)

    fun isIndividual(color: PaletteColor, blockId: Long?, blocks: List<HabitBlock>): Boolean =
        color != forBlock(blockId, blocks)

    fun forContainer(containerId: String?, containers: List<OrganizationalItem>): PaletteColor =
        containers.firstOrNull { it.key == containerId }?.color ?: appDefault

    fun afterContainerChange(
        currentColor: PaletteColor,
        newContainerId: String?,
        hasIndividualColor: Boolean,
        containers: List<OrganizationalItem>
    ): PaletteColor = if (hasIndividualColor) currentColor else forContainer(newContainerId, containers)

    fun isIndividualForContainer(
        color: PaletteColor,
        containerId: String?,
        containers: List<OrganizationalItem>
    ): Boolean = color != forContainer(containerId, containers)
}
