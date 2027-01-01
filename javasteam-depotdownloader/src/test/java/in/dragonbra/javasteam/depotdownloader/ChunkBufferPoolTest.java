package in.dragonbra.javasteam.depotdownloader;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ChunkBufferPoolTest {

    private static final int MIB = 1024 * 1024;

    @Test
    public void rentsTheSmallestSizeThatFitsTheRequest() {
        var pool = new ChunkBufferPool(4);

        Assertions.assertEquals(ChunkBufferPool.MIN_BUFFER_SIZE, pool.rent(0).length);
        Assertions.assertEquals(ChunkBufferPool.MIN_BUFFER_SIZE, pool.rent(1).length);
        Assertions.assertEquals(ChunkBufferPool.MIN_BUFFER_SIZE, pool.rent(ChunkBufferPool.MIN_BUFFER_SIZE).length);
        Assertions.assertEquals(8 * 1024, pool.rent(ChunkBufferPool.MIN_BUFFER_SIZE + 1).length);
        Assertions.assertEquals(8 * 1024, pool.rent(8 * 1024).length);
        Assertions.assertEquals(256 * 1024, pool.rent(200_000).length);
        Assertions.assertEquals(MIB, pool.rent(MIB - 1).length);
        Assertions.assertEquals(MIB, pool.rent(MIB).length);
        Assertions.assertEquals(ChunkBufferPool.BUFFER_SIZE, pool.rent(MIB + 1).length);
        Assertions.assertEquals(ChunkBufferPool.BUFFER_SIZE, pool.rent(ChunkBufferPool.BUFFER_SIZE).length);
    }

    @Test
    public void everyRentedBufferHoldsTheRequest() {
        var pool = new ChunkBufferPool(4);

        for (int size = 0; size <= ChunkBufferPool.BUFFER_SIZE; size += 997) {
            var length = pool.rent(size).length;
            Assertions.assertTrue(length >= size, "rent(" + size + ") returned " + length + " bytes");
            // Never more than twice the request, apart from the smallest size.
            Assertions.assertTrue(
                length <= Math.max(ChunkBufferPool.MIN_BUFFER_SIZE, 2 * size),
                "rent(" + size + ") returned " + length + " bytes"
            );
        }
    }

    @Test
    public void reusesABufferThatWasGivenBack() {
        var pool = new ChunkBufferPool(4);

        var first = pool.rent(100);
        pool.giveBack(first);

        Assertions.assertEquals(1, pool.getIdleCount());
        Assertions.assertSame(first, pool.rent(200));
        Assertions.assertEquals(0, pool.getIdleCount());

        // The pool is empty again, so this one is new.
        Assertions.assertNotSame(first, pool.rent(100));
    }

    @Test
    public void aBufferIsOnlyReusedForRequestsOfItsSize() {
        var pool = new ChunkBufferPool(4);

        var small = pool.rent(100);
        pool.giveBack(small);

        // A larger request does not fit it, and a small one must not be handed a large buffer.
        var large = pool.rent(MIB);
        Assertions.assertNotSame(small, large);
        Assertions.assertEquals(1, pool.getIdleCount());

        pool.giveBack(large);
        Assertions.assertSame(small, pool.rent(100));
        Assertions.assertSame(large, pool.rent(MIB));
    }

    @Test
    public void aRequestAboveTheLargestSizeGetsItsOwnBufferWhichIsNotKept() {
        var pool = new ChunkBufferPool(4);

        var large = pool.rent(ChunkBufferPool.BUFFER_SIZE + 1);
        Assertions.assertEquals(ChunkBufferPool.BUFFER_SIZE + 1, large.length);

        pool.giveBack(large);
        Assertions.assertEquals(0, pool.getIdleCount());
    }

    @Test
    public void aBufferOfAnUnknownSizeIsNotKept() {
        var pool = new ChunkBufferPool(4);

        pool.giveBack(new byte[5000]);

        Assertions.assertEquals(0, pool.getIdleCount());
    }

    @Test
    public void keepsNoMoreIdleBytesThanTheBudget() {
        var pool = new ChunkBufferPool(2);

        var a = pool.rent(ChunkBufferPool.BUFFER_SIZE);
        var b = pool.rent(ChunkBufferPool.BUFFER_SIZE);
        var c = pool.rent(ChunkBufferPool.BUFFER_SIZE);

        pool.giveBack(a);
        pool.giveBack(b);
        pool.giveBack(c);

        Assertions.assertEquals(2, pool.getIdleCount());
    }

    @Test
    public void aFullBudgetMakesRoomBySizesThatAreNoLongerRented() {
        var pool = new ChunkBufferPool(1);

        // Small buffers fill the whole budget, as after a run of small chunks.
        int smallBuffers = ChunkBufferPool.BUFFER_SIZE / ChunkBufferPool.MIN_BUFFER_SIZE;
        for (int i = 0; i < smallBuffers; i++) {
            pool.giveBack(new byte[ChunkBufferPool.MIN_BUFFER_SIZE]);
        }
        Assertions.assertEquals(smallBuffers, pool.getIdleCount());

        // Now only large buffers are in demand: one must be kept, at the cost of small ones.
        var large = pool.rent(MIB);
        pool.giveBack(large);

        Assertions.assertSame(large, pool.rent(MIB));
        Assertions.assertEquals(smallBuffers - MIB / ChunkBufferPool.MIN_BUFFER_SIZE, pool.getIdleCount());
    }

    @Test
    public void aFullBudgetKeepsTheSizeThatWasRentedLast() {
        var pool = new ChunkBufferPool(1);

        var small = pool.rent(1);
        var large = pool.rent(ChunkBufferPool.BUFFER_SIZE);

        // The large size was rented after the small one, so its idle buffer is not given up for it.
        pool.giveBack(large);
        pool.giveBack(small);

        Assertions.assertEquals(1, pool.getIdleCount());
        Assertions.assertSame(large, pool.rent(ChunkBufferPool.BUFFER_SIZE));
    }

    @Test
    public void aPoolWithoutBudgetKeepsNothing() {
        var pool = new ChunkBufferPool(0);

        pool.giveBack(pool.rent(1));

        Assertions.assertEquals(0, pool.getIdleCount());
    }

    @Test
    public void theBudgetHoldsManySmallBuffers() {
        var pool = new ChunkBufferPool(1);

        for (int i = 0; i < 100; i++) {
            pool.giveBack(new byte[ChunkBufferPool.MIN_BUFFER_SIZE]);
        }

        Assertions.assertEquals(100, pool.getIdleCount());
    }

    @Test
    public void rentingFreesBudget() {
        var pool = new ChunkBufferPool(1);

        var a = pool.rent(ChunkBufferPool.BUFFER_SIZE);
        var b = pool.rent(ChunkBufferPool.BUFFER_SIZE);

        pool.giveBack(a);
        Assertions.assertSame(a, pool.rent(ChunkBufferPool.BUFFER_SIZE));

        pool.giveBack(b);
        Assertions.assertEquals(1, pool.getIdleCount());
    }

    @Test
    public void clearDropsTheIdleBuffers() {
        var pool = new ChunkBufferPool(1);

        pool.giveBack(pool.rent(ChunkBufferPool.BUFFER_SIZE));
        pool.clear();

        Assertions.assertEquals(0, pool.getIdleCount());

        // The budget is free again as well.
        pool.giveBack(pool.rent(ChunkBufferPool.BUFFER_SIZE));
        Assertions.assertEquals(1, pool.getIdleCount());
    }
}
