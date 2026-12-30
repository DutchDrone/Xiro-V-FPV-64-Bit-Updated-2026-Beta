package nl.xiro.xplorerv.telemetry

class BoundedRingBuffer<T>(private val capacity: Int) {
    private val items = ArrayDeque<T>(capacity.coerceAtLeast(1))

    @Synchronized
    fun add(item: T) {
        if (items.size >= capacity) items.removeFirst()
        items.addLast(item)
    }

    @Synchronized
    fun snapshot(): List<T> = items.toList()

    @Synchronized
    fun clear() {
        items.clear()
    }

    @Synchronized
    fun size(): Int = items.size
}
