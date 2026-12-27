package com.vibeaddons.features.galaxyhand;

public final class PreviewWorker implements Runnable {
   public static final int BG_W = 160;
   public static final int BG_H = 90;
   private final GalaxySettings live;
   private final GalaxySettings snapshot = new GalaxySettings();
   private final long start = System.nanoTime();
   private volatile boolean running = true;
   public volatile int styleOverride = -1;
   public volatile int lookOverride = -1;
   private int[] bgBack = new int[14400];
   private int[] handBack = new int[25200];
   private int[] bgFront = new int[14400];
   private int[] handFront = new int[25200];
   private boolean fresh;
   /** 0 = hand, 1 = whole body; eases toward the "Whole body" setting. */
   private double body = -1.0;
   private long last;

   public PreviewWorker(GalaxySettings live) {
      this.live = live;
   }

   public void start() {
      Thread th = new Thread(this, "Galaxy Hand preview");
      th.setDaemon(true);
      th.setPriority(4);
      th.start();
   }

   public void stop() {
      this.running = false;
   }

   @Override
   public void run() {
      while (this.running) {
         long begin = System.nanoTime();
         this.snapshot.copyFrom(this.live);
         if (this.styleOverride >= 0) {
            this.snapshot.style = this.styleOverride;
         }
         if (this.lookOverride >= 0) {
            this.snapshot.look = this.lookOverride;
         }

         double t = (begin - this.start) / 1.0E9;
         double target = this.snapshot.wholeBody ? 1.0 : 0.0;
         if (this.body < 0.0) {
            this.body = target;
         } else {
            double step = (begin - this.last) / 1.0E9 / 0.6;   // 0.6 s transition
            this.body = target > this.body ? Math.min(target, this.body + step) : Math.max(target, this.body - step);
         }
         this.last = begin;
         double eased = this.body * this.body * (3.0 - 2.0 * this.body);
         double yaw01 = t * 0.015 % 1.0;
         double phase = GalaxyData.vaporPhase();
         double angle = GalaxyData.vaporAngle01(this.snapshot);

         try {
            GalaxyPreview.renderBackground(this.bgBack, 160, 90, this.snapshot, t, phase, angle, yaw01, 0.5);
            GalaxyPreview.renderPreview(this.handBack, this.snapshot, t, phase, angle, yaw01, 0.5, 1.0, eased);
         } catch (Throwable var17) {
         }

         synchronized (this) {
            int[] a = this.bgFront;
            this.bgFront = this.bgBack;
            this.bgBack = a;
            int[] b = this.handFront;
            this.handFront = this.handBack;
            this.handBack = b;
            this.fresh = true;
         }

         long sleep = 33333333L - (System.nanoTime() - begin);
         if (sleep > 0L) {
            try {
               Thread.sleep(sleep / 1000000L, (int)(sleep % 1000000L));
            } catch (InterruptedException var15) {
               return;
            }
         }
      }
   }

   public synchronized boolean takeFrame(PreviewWorker.FrameConsumer c) {
      if (!this.fresh) {
         return false;
      } else {
         this.fresh = false;
         c.accept(this.bgFront, this.handFront);
         return true;
      }
   }

   public interface FrameConsumer {
      void accept(int[] var1, int[] var2);
   }
}
