package com.hp.citadelopt.web;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.RandomAccess;
import java.util.Set;

/** 将顺序列表与查找集合一次发布。修改很少，渲染时只读不可变快照。 */
public final class PatreonNames extends AbstractList<String> implements RandomAccess {
    private record Snapshot(List<String> names, Set<String> index) {
        Snapshot(List<String> owned) {
            this(owned, new HashSet<>(owned));
        }
    }

    private volatile Snapshot state;

    PatreonNames(List<String> initial) {
        state = new Snapshot(new ArrayList<>(initial));
    }

    Object version() {
        return state;
    }

    synchronized boolean replaceIfCurrent(Object expected, List<String> remote) {
        if (state != expected) {
            return false;
        }
        state = new Snapshot(new ArrayList<>(remote));
        modCount++;
        return true;
    }

    public boolean containsName(String name) {
        return state.index().contains(name);
    }

    @Override
    public boolean contains(Object name) {
        return state.names().contains(name);
    }

    @Override
    public String get(int index) {
        return state.names().get(index);
    }

    @Override
    public int size() {
        return state.names().size();
    }

    @Override
    public synchronized String set(int index, String value) {
        List<String> copy = new ArrayList<>(state.names());
        String old = copy.set(index, value);
        state = new Snapshot(copy);
        return old;
    }

    @Override
    public synchronized void add(int index, String value) {
        List<String> copy = new ArrayList<>(state.names());
        copy.add(index, value);
        state = new Snapshot(copy);
        modCount++;
    }

    @Override
    public synchronized String remove(int index) {
        List<String> copy = new ArrayList<>(state.names());
        String old = copy.remove(index);
        state = new Snapshot(copy);
        modCount++;
        return old;
    }

    @Override
    protected synchronized void removeRange(int fromIndex, int toIndex) {
        List<String> copy = new ArrayList<>(state.names());
        copy.subList(fromIndex, toIndex).clear();
        state = new Snapshot(copy);
        modCount++;
    }
}
