package day3

import day2.*
import java.util.concurrent.atomic.*

class FAABasedQueue<E> : Queue<E> {
    private val head: AtomicReference<Segment>
    private val tail: AtomicReference<Segment>
    private val enqIdx = AtomicLong(0)
    private val deqIdx = AtomicLong(0)

    init {
        val dummy = Segment(0)
        head = AtomicReference(dummy)
        tail = AtomicReference(dummy)
    }

    override fun enqueue(element: E) {
        while (true) {
            val curTail = tail.get()
            val i = enqIdx.getAndIncrement()
            val segment = findSegment(curTail, i / SEGMENT_SIZE)
            moveTailForward(segment)
            if (segment.cells.compareAndSet((i % SEGMENT_SIZE).toInt(), null, element)) {
                return
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun dequeue(): E? {
        while (true) {
            if (!shouldTryToDequeue()) {
                return null
            }
            val curHead = head.get()
            val i = deqIdx.getAndIncrement()
            val segment = findSegment(curHead, i / SEGMENT_SIZE)
            moveHeadForward(segment)
            val cellIdx = (i % SEGMENT_SIZE).toInt()
            if (segment.cells.compareAndSet(cellIdx, null, POISONED)) {
                continue
            }
            val element = segment.cells.get(cellIdx) as E
            segment.cells.set(cellIdx, null)
            return element
        }
    }

    private fun shouldTryToDequeue(): Boolean {
        val curDeqIdx = deqIdx.get()
        val curEnqIdx = enqIdx.get()
        return curDeqIdx < curEnqIdx
    }

    private fun findSegment(start: Segment, id: Long): Segment {
        var cur = start
        while (cur.id < id) {
            val next = cur.next.get()
            if (next == null) {
                cur.next.compareAndSet(null, Segment(cur.id + 1))
            } else {
                cur = next
            }
        }
        return cur
    }

    private fun moveTailForward(segment: Segment) {
        while (true) {
            val curTail = tail.get()
            if (curTail.id >= segment.id) {
                return
            }
            if (tail.compareAndSet(curTail, segment)) {
                return
            }
        }
    }

    private fun moveHeadForward(segment: Segment) {
        while (true) {
            val curHead = head.get()
            if (curHead.id >= segment.id) {
                return
            }
            if (head.compareAndSet(curHead, segment)) {
                return
            }
        }
    }
}

private class Segment(val id: Long) {
    val next = AtomicReference<Segment?>(null)
    val cells = AtomicReferenceArray<Any?>(SEGMENT_SIZE)
}

private val POISONED = Any()

// DO NOT CHANGE THIS CONSTANT
private const val SEGMENT_SIZE = 2