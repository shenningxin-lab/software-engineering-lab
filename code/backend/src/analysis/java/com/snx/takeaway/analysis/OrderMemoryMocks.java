package com.snx.takeaway.analysis;

/**
 * 实验四：订单回执生命周期的回归检查。仅使用局部 Java 对象。
 * 保留修复前的四个验证入口，便于对照 JVM 和 JBMC 的结果。
 */
public final class OrderMemoryMocks {
  private OrderMemoryMocks() {}

  private static final class ReceiptSlot {
    private byte[] receipt = new byte[16];

    // 归还后立即解除引用，重复请求不再改变槽位。
    boolean release() {
      if (receipt == null) return false;
      receipt = null;
      return true;
    }
  }

  // M05：取消时清除缓存持有的回执。
  private static void cancel(ReceiptSlot slot) {
    slot.release();
  }

  public static void memoryLeak() {
    ReceiptSlot slot = new ReceiptSlot();
    cancel(slot);
    assert slot.receipt == null : "RECEIPT_RETAINED_AFTER_CANCEL";
  }

  // M06：统一清理阶段负责归还，回调不再提前归还。
  private static boolean finish(ReceiptSlot slot) {
    return slot.release();
  }

  public static void doubleFree() {
    ReceiptSlot slot = new ReceiptSlot();
    boolean accepted = finish(slot);
    assert accepted : "DUPLICATE_RECEIPT_RELEASE";
    assert slot.receipt == null : "RECEIPT_NOT_RELEASED";
  }

  // M07：待付款时尚无回执，长度按 0 处理。
  private static int receiptSize(byte[] receipt) {
    return receipt == null ? 0 : receipt.length;
  }

  public static void nullDereference() {
    int size = receiptSize(null);
    assert size == 0 : "MISSING_RECEIPT_SIZE";
  }

  public static void controls() {
    ReceiptSlot cancelled = new ReceiptSlot();
    cancel(cancelled);
    assert cancelled.receipt == null;
    ReceiptSlot delivered = new ReceiptSlot();
    boolean accepted = finish(delivered);
    assert accepted && delivered.receipt == null;
    assert receiptSize(null) == 0;
    assert receiptSize(new byte[16]) == 16;
    assert receiptSize(new byte[0]) == 0;
  }

  public static void main(String[] args) {
    if (!OrderMemoryMocks.class.desiredAssertionStatus()) {
      throw new IllegalStateException("Run with java -ea");
    }
    controls();
    System.out.println("Controls: PASS");
    memoryLeak();
    System.out.println("M05 PASS: cancelled receipt cleared");
    doubleFree();
    System.out.println("M06 PASS: receipt released once");
    nullDereference();
    System.out.println("M07 PASS: missing receipt size is zero");
  }
}
