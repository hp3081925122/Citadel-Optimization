package com.hp.citadelopt.pathfinding;

import it.unimi.dsi.fastutil.objects.Reference2ReferenceLinkedOpenHashMap;
import java.util.AbstractQueue;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 寻路任务按提交顺序取出，按任务实例直接摘除。取消旧目标时不扫描或移动其余工作。
 * 缩容只限制新的提交，已经排队的任务仍由原来的工作线程处理。
 */
final class PathTaskQueue extends AbstractQueue<Runnable> implements BlockingQueue<Runnable> {
    private final Reference2ReferenceLinkedOpenHashMap<Object, Runnable> tasks;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notEmpty = lock.newCondition();
    private final Condition notFull = lock.newCondition();
    private volatile int capacity;

    PathTaskQueue(int capacity) {
        this.capacity = capacity;
        this.tasks = new Reference2ReferenceLinkedOpenHashMap<>(capacity);
    }

    void resize(int limit) {
        if (capacity == limit) {
            return;
        }
        lock.lock();
        try {
            capacity = limit;
            notFull.signalAll();
        } finally {
            lock.unlock();
        }
    }

    private void enqueue(Runnable task) {
        // submit 每次产生唯一的 Future。兼容外部通过 execute 多次提交同一个实例。
        if (tasks.putIfAbsent(task, task) != null) {
            tasks.put(new Object(), task);
        }
        notEmpty.signal();
    }

    private Runnable dequeue() {
        Runnable task = tasks.removeFirst();
        notFull.signal();
        return task;
    }

    @Override
    public boolean offer(Runnable task) {
        Objects.requireNonNull(task);
        lock.lock();
        try {
            if (tasks.size() >= capacity) {
                return false;
            }
            enqueue(task);
            return true;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void put(Runnable task) throws InterruptedException {
        Objects.requireNonNull(task);
        lock.lockInterruptibly();
        try {
            while (tasks.size() >= capacity) {
                notFull.await();
            }
            enqueue(task);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean offer(Runnable task, long timeout, TimeUnit unit) throws InterruptedException {
        Objects.requireNonNull(task);
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (tasks.size() >= capacity) {
                if (nanos <= 0) {
                    return false;
                }
                nanos = notFull.awaitNanos(nanos);
            }
            enqueue(task);
            return true;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Runnable take() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (tasks.isEmpty()) {
                notEmpty.await();
            }
            return dequeue();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Runnable poll(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (tasks.isEmpty()) {
                if (nanos <= 0) {
                    return null;
                }
                nanos = notEmpty.awaitNanos(nanos);
            }
            return dequeue();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Runnable poll() {
        lock.lock();
        try {
            return tasks.isEmpty() ? null : dequeue();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Runnable peek() {
        lock.lock();
        try {
            return tasks.isEmpty() ? null : tasks.get(tasks.firstKey());
        } finally {
            lock.unlock();
        }
    }

    void unlinkFuture(Runnable task) {
        lock.lock();
        try {
            if (tasks.remove(task) != null) {
                notFull.signal();
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int size() {
        lock.lock();
        try {
            return tasks.size();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int remainingCapacity() {
        lock.lock();
        try {
            return Math.max(0, capacity - tasks.size());
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int drainTo(Collection<? super Runnable> target) {
        return drainTo(target, Integer.MAX_VALUE);
    }

    @Override
    public int drainTo(Collection<? super Runnable> target, int maxElements) {
        Objects.requireNonNull(target);
        if (target == this) {
            throw new IllegalArgumentException("Cannot drain to the same queue");
        }
        lock.lock();
        try {
            int count = Math.max(0, Math.min(tasks.size(), maxElements));
            for (int i = 0; i < count; i++) {
                target.add(tasks.get(tasks.firstKey()));
                dequeue();
            }
            return count;
        } finally {
            lock.unlock();
        }
    }

    // 只有外部检查、显式移除或线程池清理才走迭代器，工作线程始终直接取队首。
    @Override
    public Iterator<Runnable> iterator() {
        Object[] keys;
        Runnable[] values;
        lock.lock();
        try {
            keys = tasks.keySet().toArray();
            values = tasks.values().toArray(new Runnable[tasks.size()]);
        } finally {
            lock.unlock();
        }
        Iterator<Runnable> snapshot = Arrays.asList(values).iterator();
        return new Iterator<>() {
            private int index;
            private Object current;

            @Override
            public boolean hasNext() {
                return snapshot.hasNext();
            }

            @Override
            public Runnable next() {
                Runnable value = snapshot.next();
                current = keys[index++];
                return value;
            }

            @Override
            public void remove() {
                if (current == null) {
                    throw new IllegalStateException();
                }
                lock.lock();
                try {
                    if (tasks.remove(current) != null) {
                        notFull.signal();
                    }
                    current = null;
                } finally {
                    lock.unlock();
                }
            }
        };
    }
}
