# Vibe Addons - Music Display audio helper (Auto sync).
# Listens to what the PC is playing (WASAPI loopback of the default output device; nothing is recorded or saved)
# and prints, every half second, the loudness of the voice range (about 300-3400 Hz) in 20 ms steps:
#   {"t":<epoch ms of the first step>,"e":[...]}
# Exits on its own when Minecraft closes.
param([int]$ParentPid = 0)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)

Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;

namespace VibeAudio {
   [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class MMDeviceEnumeratorCom {}

   [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IMMDeviceEnumerator {
      int EnumAudioEndpoints(int dataFlow, int mask, out IntPtr devices);
      int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice device);
   }

   [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IMMDevice {
      int Activate(ref Guid iid, int clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object iface);
   }

   [ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IAudioClient {
      int Initialize(int shareMode, int streamFlags, long bufferDuration, long periodicity, IntPtr format, IntPtr sessionGuid);
      int GetBufferSize(out uint frames);
      int GetStreamLatency(out long latency);
      int GetCurrentPadding(out uint padding);
      int IsFormatSupported(int shareMode, IntPtr format, out IntPtr closest);
      int GetMixFormat(out IntPtr format);
      int GetDevicePeriod(out long def, out long min);
      int Start();
      int Stop();
      int Reset();
      int SetEventHandle(IntPtr h);
      int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object service);
   }

   [ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IAudioCaptureClient {
      int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong devicePos, out ulong qpcPos);
      int ReleaseBuffer(uint frames);
      int GetNextPacketSize(out uint frames);
   }

   public class Capture {
      IAudioClient client;
      IAudioCaptureClient cap;
      public int Rate;
      int channels;
      bool isFloat;
      int bits;
      // Voice-range filter: one-pole high-pass at 300 Hz then low-pass at 3400 Hz.
      double hpA, lpA, hpPrevIn, hpPrevOut, lpOut;
      double sum;
      int count;
      int binFrames;
      public System.Collections.Generic.List<double> Bins = new System.Collections.Generic.List<double>();
      public long FirstBinAt = 0;

      static long Now() { return DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(); }

      public Capture() {
         var en = (IMMDeviceEnumerator)new MMDeviceEnumeratorCom();
         IMMDevice dev;
         Marshal.ThrowExceptionForHR(en.GetDefaultAudioEndpoint(0, 0, out dev));
         Guid iidClient = typeof(IAudioClient).GUID;
         object o;
         Marshal.ThrowExceptionForHR(dev.Activate(ref iidClient, 23, IntPtr.Zero, out o));
         client = (IAudioClient)o;
         IntPtr fmt;
         Marshal.ThrowExceptionForHR(client.GetMixFormat(out fmt));
         ushort tag = (ushort)Marshal.ReadInt16(fmt, 0);
         channels = Marshal.ReadInt16(fmt, 2);
         Rate = Marshal.ReadInt32(fmt, 4);
         bits = Marshal.ReadInt16(fmt, 14);
         isFloat = tag == 3 || (tag == 0xFFFE && bits == 32);
         // AUDCLNT_STREAMFLAGS_LOOPBACK, 1 s buffer.
         Marshal.ThrowExceptionForHR(client.Initialize(0, 0x20000, 10000000, 0, fmt, IntPtr.Zero));
         Guid iidCap = typeof(IAudioCaptureClient).GUID;
         Marshal.ThrowExceptionForHR(client.GetService(ref iidCap, out o));
         cap = (IAudioCaptureClient)o;
         double dt = 1.0 / Rate;
         double rcH = 1.0 / (2 * Math.PI * 300.0), rcL = 1.0 / (2 * Math.PI * 3400.0);
         hpA = rcH / (rcH + dt);
         lpA = dt / (rcL + dt);
         binFrames = Rate / 50;
         Marshal.ThrowExceptionForHR(client.Start());
      }

      readonly float[] one = new float[1];

      double Sample(IntPtr data, long i) {
         if (isFloat) {
            Marshal.Copy(IntPtr.Add(data, (int)(i * 4)), one, 0, 1);
            return one[0];
         }
         if (bits == 16) {
            return Marshal.ReadInt16(data, (int)(i * 2)) / 32768.0;
         }
         if (bits == 32) {
            return Marshal.ReadInt32(data, (int)(i * 4)) / 2147483648.0;
         }
         return 0.0;
      }

      void Push(double x) {
         double hp = hpA * (hpPrevOut + x - hpPrevIn);
         hpPrevIn = x;
         hpPrevOut = hp;
         lpOut += lpA * (hp - lpOut);
         sum += lpOut * lpOut;
         if (++count >= binFrames) {
            Bins.Add(Math.Sqrt(sum / count));
            sum = 0;
            count = 0;
         }
      }

      void PushSilence(long frames) {
         for (long f = 0; f < frames; f++) Push(0.0);
      }

      public void Poll() {
         uint next;
         Marshal.ThrowExceptionForHR(cap.GetNextPacketSize(out next));
         long now = Now();
         if (next == 0) {
            // Loopback sends nothing while the PC is silent: keep the clock going with silence.
            if (FirstBinAt != 0) {
               long expect = (now - FirstBinAt) * Rate / 1000 - (long)Bins.Count * binFrames - count;
               if (expect > Rate / 10) PushSilence(expect);
            }
            return;
         }
         while (next > 0) {
            IntPtr data; uint frames, flags; ulong dp, qp;
            Marshal.ThrowExceptionForHR(cap.GetBuffer(out data, out frames, out flags, out dp, out qp));
            if (FirstBinAt == 0) {
               uint pad;
               client.GetCurrentPadding(out pad);
               FirstBinAt = now - (long)pad * 1000 / Rate;
            }
            bool silent = (flags & 2) != 0;
            for (long f = 0; f < frames; f++) {
               double m = 0;
               if (!silent) {
                  for (int c = 0; c < channels; c++) m += Sample(data, f * channels + c);
                  m /= channels;
               }
               Push(m);
            }
            cap.ReleaseBuffer(frames);
            Marshal.ThrowExceptionForHR(cap.GetNextPacketSize(out next));
         }
      }

      /** Hands over the finished bins and moves the start time past them. */
      public string Take() {
         if (Bins.Count == 0) return null;
         var sb = new System.Text.StringBuilder();
         sb.Append("{\"t\":").Append(FirstBinAt).Append(",\"e\":[");
         for (int i = 0; i < Bins.Count; i++) {
            if (i > 0) sb.Append(',');
            sb.Append(Bins[i].ToString("0.#####", System.Globalization.CultureInfo.InvariantCulture));
         }
         sb.Append("]}");
         Bins.Clear();
         // Re-anchor to the wall clock each time so a dropped packet can't leave the times off for good.
         FirstBinAt = Now() - (long)count * 1000 / Rate;
         return sb.ToString();
      }
   }
}
'@

$cap = New-Object VibeAudio.Capture
$sw = [Diagnostics.Stopwatch]::StartNew()
$lastOut = 0
$lastCheck = 0
while ($true) {
   $cap.Poll()
   $ms = $sw.ElapsedMilliseconds
   if ($ms - $lastOut -ge 500) {
      $lastOut = $ms
      $line = $cap.Take()
      if ($line) {
         [Console]::Out.WriteLine($line)
         [Console]::Out.Flush()
      }
   }
   if ($ms - $lastCheck -ge 2000) {
      $lastCheck = $ms
      if ($ParentPid -gt 0 -and -not (Get-Process -Id $ParentPid -ErrorAction SilentlyContinue)) { exit }
   }
   Start-Sleep -Milliseconds 10
}
