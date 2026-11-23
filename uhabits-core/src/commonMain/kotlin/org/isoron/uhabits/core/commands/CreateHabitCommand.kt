/*
 * Copyright (C) 2016-2025 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.isoron.uhabits.core.commands

import org.isoron.uhabits.core.containers.ContainerId
import org.isoron.uhabits.core.containers.IconRef
import org.isoron.uhabits.core.containers.facade.HabitOrganizationFacade
import org.isoron.uhabits.core.containers.facade.OrganizationAuthorityMode
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.ModelFactory
import org.isoron.uhabits.core.models.sqlite.SQLiteHabitList

data class CreateHabitCommand(
    val modelFactory: ModelFactory,
    val habitList: HabitList,
    val model: Habit,
    val initialContainerId: ContainerId? = null,
    val organizationFacade: HabitOrganizationFacade? = null,
    val initialVisualIdentity: IconRef? = null
) : Command {
    override fun run() {
        val habit = modelFactory.buildHabit()
        habit.copyFrom(model)
        if (organizationFacade?.mode == OrganizationAuthorityMode.CONTAINER_LOCAL) {
            habit.blockId = null
        }
        habitList.add(habit)
        habit.recompute()
        if (organizationFacade?.mode == OrganizationAuthorityMode.CONTAINER_LOCAL) {
            val habitUuid = habit.uuid ?: model.uuid
            if (habitUuid != null) {
                organizationFacade.placeNewHabit(habitUuid, initialContainerId)
                if (initialVisualIdentity != null && initialVisualIdentity !is IconRef.None) {
                    organizationFacade.setHabitVisualIdentity(habitUuid, initialVisualIdentity)
                }
            }
            habitList.resort()
        } else {
            (habitList as? SQLiteHabitList)?.syncManager?.enqueueHabitCreate(habit)
        }
    }
}
