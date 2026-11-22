package org.isoron.platform

import kotlinx.coroutines.asContextElement

actual class ThreadLocalState<T> actual constructor(initializer: () -> T) {
    private val state = ThreadLocal.withInitial(initializer)
    actual fun get(): T = state.get()
    actual fun set(value: T) = state.set(value)
    actual fun clear() = state.remove()

    internal fun asContextElement(value: T) = state.asContextElement(value)
}
