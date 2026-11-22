/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.core.sync

import kotlinx.coroutines.withContext

suspend fun <T> SyncManager.withCapturePausedSuspend(block: suspend () -> T): T =
    withContext(capturePaused.asContextElement(true)) { block() }
