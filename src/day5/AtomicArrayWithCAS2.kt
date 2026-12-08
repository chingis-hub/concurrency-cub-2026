@file:Suppress("DuplicatedCode", "UNCHECKED_CAST")

package day5

import java.util.concurrent.atomic.*

// This implementation never stores `null` values.
class AtomicArrayWithCAS2<E : Any>(size: Int, initialValue: E) {
    private val array = AtomicReferenceArray<Any?>(size)

    init {
        // Fill array with the initial value.
        for (i in 0 until size) {
            array[i] = initialValue
        }
    }

    fun get(index: Int): E? {
        return when (val value = array[index]) {
            is AtomicArrayWithCAS2<*>.CAS2Descriptor -> value.valueAt(index) as E?
            is AtomicArrayWithCAS2<*>.DCSSDescriptor -> value.expected as E?
            else -> value as E?
        }
    }

    fun cas2(
        index1: Int, expected1: E?, update1: E?,
        index2: Int, expected2: E?, update2: E?
    ): Boolean {
        require(index1 != index2) { "The indices should be different" }
        val descriptor = if (index1 < index2) {
            CAS2Descriptor(index1, expected1, update1, index2, expected2, update2)
        } else {
            CAS2Descriptor(index2, expected2, update2, index1, expected1, update1)
        }
        if (!descriptor.installFirst()) {
            return false
        }
        descriptor.apply()
        return descriptor.status.get() === Status.SUCCESS
    }

    private fun help(value: Any?): Boolean {
        return when (value) {
            is AtomicArrayWithCAS2<*>.CAS2Descriptor -> {
                value.apply()
                true
            }
            is AtomicArrayWithCAS2<*>.DCSSDescriptor -> {
                value.apply()
                true
            }
            else -> false
        }
    }

    inner class CAS2Descriptor(
        private val index1: Int,
        private val expected1: Any?,
        private val update1: Any?,
        private val index2: Int,
        private val expected2: Any?,
        private val update2: Any?
    ) {
        val status = AtomicReference(Status.UNDECIDED)

        fun installFirst(): Boolean {
            while (true) {
                val current = array[index1]
                if (help(current)) {
                    continue
                }
                if (current != expected1) {
                    status.set(Status.FAILED)
                    return false
                }
                if (array.compareAndSet(index1, current, this)) {
                    return true
                }
            }
        }

        fun apply() {
            if (status.get() === Status.UNDECIDED) {
                if (installSecond()) {
                    status.compareAndSet(Status.UNDECIDED, Status.SUCCESS)
                } else {
                    status.compareAndSet(Status.UNDECIDED, Status.FAILED)
                }
            }
            updateCells()
        }

        private fun installSecond(): Boolean {
            while (true) {
                if (status.get() !== Status.UNDECIDED) {
                    return status.get() === Status.SUCCESS
                }
                val current = array[index2]
                if (current === this) {
                    return true
                }
                if (help(current)) {
                    continue
                }
                if (current != expected2) {
                    return false
                }
                val doubleCompareDescriptor = DCSSDescriptor(index2, current, this)
                if (array.compareAndSet(index2, current, doubleCompareDescriptor)) {
                    doubleCompareDescriptor.apply()
                }
            }
        }

        private fun updateCells() {
            if (status.get() === Status.SUCCESS) {
                array.compareAndSet(index1, this, update1)
                array.compareAndSet(index2, this, update2)
            } else {
                array.compareAndSet(index1, this, expected1)
                array.compareAndSet(index2, this, expected2)
            }
        }

        fun valueAt(index: Int): Any? {
            val success = status.get() === Status.SUCCESS
            return if (index == index1) {
                if (success) {
                    update1
                } else {
                    expected1
                }
            } else {
                if (success) {
                    update2
                } else {
                    expected2
                }
            }
        }
    }

    inner class DCSSDescriptor(
        private val index: Int,
        val expected: Any?,
        private val update: AtomicArrayWithCAS2<E>.CAS2Descriptor
    ) {
        fun apply() {
            if (update.status.get() === Status.UNDECIDED) {
                array.compareAndSet(index, this, update)
            } else {
                array.compareAndSet(index, this, expected)
            }
        }
    }

    enum class Status {
        UNDECIDED, SUCCESS, FAILED
    }
}