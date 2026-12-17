package com.vibeaddons.features.catcosmetics;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/**
 * Tiny per-player physics for Cat Ears and Cat Tail. Each rendered player gets one {@link State}: its movement
 * (speed in the body's frame, turn rates, vertical speed) is read from the interpolated render state, and a few
 * damped springs are stepped once per frame. Rendering the same player twice in one frame (inventory preview)
 * does not step it again. About 30 floats per player, nothing allocated per frame.
 */
final class CatMotion {
   static final int SEG = 10;
   /** Tail history: 96 samples at 60 Hz, about 1.6 seconds. */
   private static final int HIST = 96;
   private static final float HIST_DT = 1.0F / 60.0F;
   private static final float DEG = (float)(Math.PI / 180.0);
   private static final float STEP = 1.0F / 120.0F;
   private static final Map<Integer, State> STATES = new HashMap<>();
   private static long nextPrune;

   private CatMotion() {
   }

   static final class State {
      float lastAge = Float.NaN;
      double px;
      double py;
      double pz;
      float lastHeadYaw;
      float lastBodyYaw;
      float lastPitch;
      long seen;
      // Movement, smoothed. Speeds in blocks/s (forward, right, up), turn rates in deg/s.
      float vF;
      float vR;
      float vY;
      float aF;
      float aY;
      float headYawRate;
      float bodyYawRate;
      float pitchRate;
      float time;
      // Ears: back/forward, side lean, outward spread, and a twitch per ear. Angles in radians.
      float back;
      float backV;
      float side;
      float sideV;
      float spread;
      float spreadV;
      final float[] twitch = new float[2];
      final float[] twitchV = new float[2];
      float nextTwitch = 2.0F;
      // Tail: yaw (+ = toward the player's left) and pitch (+ = up) of each segment, relative to the body.
      final float[] tYaw = new float[SEG];
      final float[] tPitch = new float[SEG];
      // Base motion (one damped spring) and its recent history; segment i replays it a little later, scaled down.
      float bYaw;
      float bYawV;
      float bLift;
      float bLiftV;
      final float[] histYaw = new float[HIST];
      final float[] histLift = new float[HIST];
      int histHead;
      float histAcc;
      boolean tailInit;
   }

   /** Rest pitch of tail segment i: hangs down from the body and curls up at the tip. */
   static float restPitch(int i) {
      float t = i / (float)(SEG - 1);
      return -0.85F + 1.4F * (float)Math.pow(t, 1.4);
   }

   /** The player's state, stepped to this frame. */
   static State get(AvatarRenderState s) {
      long now = System.currentTimeMillis();
      if (now > nextPrune) {
         nextPrune = now + 5000L;
         Iterator<State> it = STATES.values().iterator();
         while (it.hasNext()) {
            if (now - it.next().seen > 10000L) {
               it.remove();
            }
         }
      }
      State st = STATES.computeIfAbsent(s.id, k -> new State());
      st.seen = now;
      step(st, s);
      return st;
   }

   private static float wrap(float deg) {
      deg %= 360.0F;
      if (deg >= 180.0F) {
         deg -= 360.0F;
      }
      if (deg < -180.0F) {
         deg += 360.0F;
      }
      return deg;
   }

   private static float clamp(float v, float lo, float hi) {
      return v < lo ? lo : v > hi ? hi : v;
   }

   private static void step(State st, AvatarRenderState s) {
      float headYaw = s.bodyRot + s.yRot;
      if (Float.isNaN(st.lastAge)) {
         reset(st, s, headYaw);
         return;
      }
      float dt = (s.ageInTicks - st.lastAge) / 20.0F;
      if (dt <= 0.0F) {
         return;
      }
      double dx = s.x - st.px;
      double dy = s.y - st.py;
      double dz = s.z - st.pz;
      if (dt > 0.25F || dx * dx + dy * dy + dz * dz > 64.0) {
         reset(st, s, headYaw);
         return;
      }
      float yawRad = s.bodyRot * DEG;
      float sin = (float)Math.sin(yawRad);
      float cos = (float)Math.cos(yawRad);
      float vx = (float)(dx / dt);
      float vz = (float)(dz / dt);
      float rawF = -vx * sin + vz * cos;
      float rawR = -vx * cos - vz * sin;
      float rawY = (float)(dy / dt);
      float a = 1.0F - (float)Math.exp(-dt / 0.06F);
      float nF = st.vF + (rawF - st.vF) * a;
      float nY = st.vY + (rawY - st.vY) * a;
      st.aF += ((nF - st.vF) / dt - st.aF) * a;
      st.aY += ((nY - st.vY) / dt - st.aY) * a;
      st.vF = nF;
      st.vY = nY;
      st.vR += (rawR - st.vR) * a;
      st.headYawRate += (wrap(headYaw - st.lastHeadYaw) / dt - st.headYawRate) * a;
      st.bodyYawRate += (wrap(s.bodyRot - st.lastBodyYaw) / dt - st.bodyYawRate) * a;
      st.pitchRate += ((s.xRot - st.lastPitch) / dt - st.pitchRate) * a;
      st.lastAge = s.ageInTicks;
      st.px = s.x;
      st.py = s.y;
      st.pz = s.z;
      st.lastHeadYaw = headYaw;
      st.lastBodyYaw = s.bodyRot;
      st.lastPitch = s.xRot;

      CatConfig c = CatConfig.get();
      int n = Math.min(8, (int)Math.ceil(dt / STEP));
      float h = dt / n;
      for (int i = 0; i < n; i++) {
         st.time += h;
         if (c.earPhysics) {
            ears(st, h, c);
         }
         if (c.tailPhysics) {
            tail(st, h, c, s);
         }
      }
      if (!c.earPhysics) {
         st.back = st.side = st.spread = 0.0F;
      }
      if (!c.tailPhysics) {
         restTail(st);
      }
   }

   private static void reset(State st, AvatarRenderState s, float headYaw) {
      st.lastAge = s.ageInTicks;
      st.px = s.x;
      st.py = s.y;
      st.pz = s.z;
      st.lastHeadYaw = headYaw;
      st.lastBodyYaw = s.bodyRot;
      st.lastPitch = s.xRot;
      st.vF = st.vR = st.vY = st.aF = st.aY = 0.0F;
      st.headYawRate = st.bodyYawRate = st.pitchRate = 0.0F;
      if (!st.tailInit) {
         restTail(st);
         st.tailInit = true;
      }
   }

   private static void restTail(State st) {
      for (int i = 0; i < SEG; i++) {
         st.tYaw[i] = 0.0F;
         st.tPitch[i] = restPitch(i);
      }
      st.bYaw = st.bYawV = st.bLift = st.bLiftV = 0.0F;
      java.util.Arrays.fill(st.histYaw, 0.0F);
      java.util.Arrays.fill(st.histLift, 0.0F);
   }

   private static void ears(State st, float h, CatConfig c) {
      float k = 170.0F;
      float d = 22.0F - 15.0F * clamp(c.earBounce, 0.0F, 1.0F);
      // Running and falling push the ears back; looking down fast makes the tips lag behind.
      float backT = clamp(st.vF * 0.09F, -0.15F, 0.55F) + clamp(-st.vY * 0.05F, -0.2F, 0.4F) + clamp(st.pitchRate * 0.002F, -0.3F, 0.3F);
      // Strafing and turning make the tips lean the other way.
      float sideT = clamp(st.vR * 0.08F + st.headYawRate * 0.0012F, -0.5F, 0.5F);
      st.backV += (k * (backT - st.back) - d * st.backV + st.aF * 0.6F) * h;
      st.sideV += (k * (sideT - st.side) - d * st.sideV) * h;
      // Jumping and landing make the ears flop outward for a moment.
      st.spreadV += (k * -st.spread - d * st.spreadV + st.aY * 0.5F) * h;
      st.back = clamp(st.back + st.backV * h, -0.5F, 0.9F);
      st.side = clamp(st.side + st.sideV * h, -0.7F, 0.7F);
      st.spread = clamp(st.spread + st.spreadV * h, -0.25F, 0.7F);
      if (c.earTwitch) {
         st.nextTwitch -= h;
         if (st.nextTwitch <= 0.0F) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            st.nextTwitch = 3.0F + r.nextFloat() * 4.0F;
            int ear = r.nextInt(3);
            if (ear != 1) {
               st.twitchV[0] += 13.0F;
            }
            if (ear != 0) {
               st.twitchV[1] += 13.0F;
            }
         }
      }
      for (int e = 0; e < 2; e++) {
         st.twitchV[e] += (-300.0F * st.twitch[e] - 16.0F * st.twitchV[e]) * h;
         st.twitch[e] += st.twitchV[e] * h;
      }
   }

   private static void tail(State st, float h, CatConfig c, AvatarRenderState s) {
      float flow = clamp(c.tailFlow, 0.0F, 1.0F);
      // Running lifts the tail toward the horizontal; falling lifts it, rising drops it.
      float lift = clamp(st.vF * 0.16F + clamp(-st.vY * 0.1F, -0.3F, 0.5F), -0.2F, 1.0F);
      if (s.isCrouching) {
         lift = Math.max(lift, 0.2F);
      }
      float sway = (0.22F + 0.14F * flow) * (float)Math.sin(st.time * 1.3F);
      float walk = (float)Math.sin(s.walkAnimationPos * 0.6662F) * Math.min(1.0F, s.walkAnimationSpeed) * 0.35F;
      // Strafing and turning swing the tail the other way.
      float yawT = clamp(st.vR * 0.14F - st.bodyYawRate * 0.003F, -1.0F, 1.0F) + sway + walk;
      // One spring near critical damping: follows smoothly, overshoots a little, never builds up.
      float k = 35.0F;
      float d = 2.0F * (float)Math.sqrt(k) * (0.75F - 0.3F * flow);
      st.bYawV += (k * (yawT - st.bYaw) - d * st.bYawV) * h;
      st.bLiftV += (k * (lift - st.bLift) - d * st.bLiftV) * h;
      st.bYaw = clamp(st.bYaw + st.bYawV * h, -1.2F, 1.2F);
      st.bLift = clamp(st.bLift + st.bLiftV * h, -0.3F, 1.0F);
      st.histAcc += h;
      while (st.histAcc >= HIST_DT) {
         st.histAcc -= HIST_DT;
         st.histHead = (st.histHead + 1) % HIST;
         st.histYaw[st.histHead] = st.bYaw;
         st.histLift[st.histHead] = st.bLift;
      }
      // Segment i shows the base motion from i * delay ago, scaled down toward the tip: the wave travels down
      // the tail and fades out instead of growing.
      float delay = (0.07F + 0.05F * flow) / HIST_DT;
      for (int i = 0; i < SEG; i++) {
         float t = i / (float)(SEG - 1);
         float back = Math.min(HIST - 2, i * delay);
         int b0 = (int)back;
         float f = back - b0;
         int i0 = (st.histHead - b0 + HIST) % HIST;
         int i1 = (i0 - 1 + HIST) % HIST;
         float yaw = st.histYaw[i0] + (st.histYaw[i1] - st.histYaw[i0]) * f;
         float lf = st.histLift[i0] + (st.histLift[i1] - st.histLift[i0]) * f;
         float fade = 1.0F - 0.2F * t;
         float rest = restPitch(i);
         st.tYaw[i] = yaw * fade;
         st.tPitch[i] = rest + (0.15F - rest) * Math.max(0.0F, lf) * fade + Math.min(0.0F, lf) * 0.4F - st.aY * 0.002F * t;
      }
   }
}
