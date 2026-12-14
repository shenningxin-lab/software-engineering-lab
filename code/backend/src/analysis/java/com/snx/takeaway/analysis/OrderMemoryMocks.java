package com.snx.takeaway.analysis;

/**
 * 实验四：订单回执的生命周期。只操作局部 Java 对象，不启动应用、不访问数据库。
 * 每个场景最多持有一个 16 字节的模拟回执，退出方法后对象可由 JVM 回收。
 */
public final class OrderMemoryMocks {
  private OrderMemoryMocks() {}

  private static final class ReceiptSlot {
    private byte[] receipt = new byte[16];

    // 只模拟归还缓冲区的所有权变化，重复归还时拒绝操作。
    boolean release() {
      if (receipt == null) return false;
      receipt = null;
      return true;
    }
  }

  // M05: Memory Leak。订单取消后，缓存仍持有不再需要的回执。
  private static void cancel(ReceiptSlot slot, boolean mock) {
    if (mock) return; // 故意跳过清理
    slot.release();
  }

  public static void memoryLeak() {
    ReceiptSlot slot = new ReceiptSlot();
    cancel(slot, true);
    assert slot.receipt == null : "RECEIPT_RETAINED_AFTER_CANCEL";
  }

  // M06: Double Free。取消回调与统一清理逻辑重复归还同一个槽位。
  private static boolean finish(ReceiptSlot slot, boolean mock) {
    if (mock) slot.release(); // 模拟取消回调提前归还
    return slot.release(); // 第二次归还只返回 false
  }

  public static void doubleFree() {
    ReceiptSlot slot = new ReceiptSlot();
    boolean accepted = finish(slot, true);
    assert accepted : "DUPLICATE_RECEIPT_RELEASE";
  }

  // M07: NULL Pointer Dereference。待付款订单尚无电子回执。
  private static int receiptSize(byte[] receipt, boolean mock) {
    if (!mock && receipt == null) return 0;
    return receipt.length;
  }

  public static void nullDereference() {
    receiptSize(null, true);
  }

  public static void controls() {
    ReceiptSlot cancelled = new ReceiptSlot();
    cancel(cancelled, false);
    assert cancelled.receipt == null;
    ReceiptSlot delivered = new ReceiptSlot();
    boolean accepted = finish(delivered, false);
    assert accepted && delivered.receipt == null;
    assert receiptSize(null, false) == 0;
    assert receiptSize(new byte[16], false) == 16;
  }

  // 本地演示只捕获指定的预期异常，未复现时以失败退出。
  public static void main(String[] args) {
    if (!OrderMemoryMocks.class.desiredAssertionStatus()) {
      throw new IllegalStateException("Run with java -ea");
    }
    controls();
    System.out.println("Controls: PASS");
    try {
      memoryLeak();
      throw new IllegalStateException("M05 did not reproduce");
    } catch (AssertionError e) {
      if (!"RECEIPT_RETAINED_AFTER_CANCEL".equals(e.getMessage())) throw e;
      System.out.println("M05 Memory Leak: 16 bytes retained at cancellation (bounded mock)");
    }
    try {
      doubleFree();
      throw new IllegalStateException("M06 did not reproduce");
    } catch (AssertionError e) {
      if (!"DUPLICATE_RECEIPT_RELEASE".equals(e.getMessage())) throw e;
      System.out.println("M06 Double Free: duplicate release rejected (ownership model)");
    }
    try {
      nullDereference();
      throw new IllegalStateException("M07 did not reproduce");
    } catch (NullPointerException expected) {
      System.out.println("M07 NULL Pointer Dereference: caught at " + expected.getStackTrace()[0]);
    }
  }
}
