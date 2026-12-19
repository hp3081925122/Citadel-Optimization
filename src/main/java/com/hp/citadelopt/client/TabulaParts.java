package com.hp.citadelopt.client;

import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import com.github.alexthe666.citadel.client.model.basic.BasicModelPart;
import com.google.common.collect.ForwardingMapEntry;
import com.google.common.collect.ImmutableList;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.RandomAccess;
import java.util.Set;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 修改发生时才丢弃旧快照，静态模型每帧只读一次快照引用。 */
@OnlyIn(Dist.CLIENT)
public final class TabulaParts {
    private TabulaParts() {
    }

    public static final class Roots extends AbstractList<AdvancedModelBox> implements RandomAccess {
        private final List<AdvancedModelBox> delegate;
        private ImmutableList<BasicModelPart> cached;

        public Roots(List<AdvancedModelBox> delegate) {
            this.delegate = delegate;
        }

        public ImmutableList<BasicModelPart> snapshot() {
            if (cached == null) {
                cached = ImmutableList.copyOf(delegate);
            }
            return cached;
        }

        @Override
        public int size() {
            return delegate.size();
        }

        @Override
        public AdvancedModelBox get(int index) {
            return delegate.get(index);
        }

        @Override
        public AdvancedModelBox set(int index, AdvancedModelBox value) {
            AdvancedModelBox old = delegate.set(index, value);
            if (old != value) {
                cached = null;
            }
            return old;
        }

        @Override
        public void add(int index, AdvancedModelBox value) {
            delegate.add(index, value);
            modCount++;
            cached = null;
        }

        @Override
        public AdvancedModelBox remove(int index) {
            AdvancedModelBox old = delegate.remove(index);
            modCount++;
            cached = null;
            return old;
        }
    }

    public static final class Cubes extends AbstractMap<String, AdvancedModelBox> {
        private final Map<String, AdvancedModelBox> delegate;
        private ImmutableList<AdvancedModelBox> cached;
        private final Set<Entry<String, AdvancedModelBox>> entries = new Entries();

        public Cubes(Map<String, AdvancedModelBox> delegate) {
            this.delegate = delegate;
        }

        public ImmutableList<AdvancedModelBox> snapshot() {
            if (cached == null) {
                cached = ImmutableList.copyOf(delegate.values());
            }
            return cached;
        }

        @Override
        public int size() {
            return delegate.size();
        }

        @Override
        public boolean containsKey(Object key) {
            return delegate.containsKey(key);
        }

        @Override
        public AdvancedModelBox get(Object key) {
            return delegate.get(key);
        }

        @Override
        public AdvancedModelBox put(String key, AdvancedModelBox value) {
            AdvancedModelBox old = delegate.put(key, value);
            cached = null;
            return old;
        }

        @Override
        public AdvancedModelBox remove(Object key) {
            AdvancedModelBox old = delegate.remove(key);
            cached = null;
            return old;
        }

        @Override
        public void clear() {
            delegate.clear();
            cached = null;
        }

        @Override
        public Set<Entry<String, AdvancedModelBox>> entrySet() {
            return entries;
        }

        // AbstractMap 的键和值视图也通过该迭代器移除元素。
        private final class Entries extends AbstractSet<Entry<String, AdvancedModelBox>> {
            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public Iterator<Entry<String, AdvancedModelBox>> iterator() {
                Iterator<Entry<String, AdvancedModelBox>> source = delegate.entrySet().iterator();
                return new Iterator<>() {
                    @Override
                    public Entry<String, AdvancedModelBox> next() {
                        Entry<String, AdvancedModelBox> entry = source.next();
                        return new ForwardingMapEntry<>() {
                            @Override
                            protected Entry<String, AdvancedModelBox> delegate() {
                                return entry;
                            }

                            @Override
                            public AdvancedModelBox setValue(AdvancedModelBox value) {
                                AdvancedModelBox old = entry.setValue(value);
                                cached = null;
                                return old;
                            }
                        };
                    }

                    @Override
                    public boolean hasNext() {
                        return source.hasNext();
                    }

                    @Override
                    public void remove() {
                        source.remove();
                        cached = null;
                    }
                };
            }
        }
    }
}
