package net.optifine.util;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

public class IteratorCache {
   // Per-thread pool: the old global deque was guarded by a monitor on every
   // entity-list iteration, with no benefit on a single-thread-at-a-time path.
   public static ThreadLocal<Deque<IteratorCache.IteratorReusable<Object>>> dequeIterators = ThreadLocal.withInitial(ArrayDeque::new);

   public static Iterator<Object> getReadOnly(List list) {
      Deque<IteratorCache.IteratorReusable<Object>> deque = dequeIterators.get();
      IteratorCache.IteratorReusable pollFirst = deque.pollFirst();
      if (pollFirst == null) {
         pollFirst = new IteratorCache.IteratorReadOnly();
      }

      pollFirst.setList(list);
      return pollFirst;
   }

   public static void finished(IteratorCache.IteratorReusable<Object> iteratorReusable) {
      Deque<IteratorCache.IteratorReusable<Object>> deque = dequeIterators.get();
      if (deque.size() <= 1000) {
         iteratorReusable.setList(null);
         deque.addLast(iteratorReusable);
      }
   }

   public static class IteratorReadOnly implements IteratorCache.IteratorReusable<Object> {
      public List<Object> list;
      public int index;
      public boolean hasNext;

      @Override
      public void setList(List<Object> list) {
         if (this.hasNext) {
            throw new RuntimeException("Iterator still used, oldList: " + this.list + ", newList: " + list);
         }

         this.list = list;
         this.index = 0;
         this.hasNext = list != null && this.index < list.size();
      }

      @Override
      public Object next() {
         if (!this.hasNext) {
            return null;
         }

         Object obj = this.list.get(this.index);
         this.index++;
         this.hasNext = this.index < this.list.size();
         return obj;
      }

      @Override
      public boolean hasNext() {
         if (!this.hasNext) {
            IteratorCache.finished(this);
            return false;
         } else {
            return this.hasNext;
         }
      }

      @Override
      public void remove() {
         throw new UnsupportedOperationException("remove");
      }
   }

   public interface IteratorReusable<E> extends Iterator<E> {
      void setList(List<E> list);
   }
}
