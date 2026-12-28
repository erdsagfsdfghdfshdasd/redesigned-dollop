$ErrorActionPreference = 'Stop'
$code = @'
using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;

[StructLayout(LayoutKind.Sequential)] public struct ActParams { public int Type; public uint Pid; public int Mode; }
[StructLayout(LayoutKind.Sequential)] public struct PropVar { public ushort vt, r1, r2, r3; public uint cb; public IntPtr data; }
[StructLayout(LayoutKind.Sequential, Pack = 2)] public struct WaveFmt { public ushort tag, ch; public uint rate, bytes; public ushort align, bits, extra; }

[ComImport, Guid("72A22D78-CDE4-431D-B8CC-843A71199B6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface IActOp { void GetActivateResult(out int hr, [MarshalAs(UnmanagedType.IUnknown)] out object o); }
[ComImport, Guid("41D949AB-9862-444A-80F6-C261334DA5EB"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface IActHandler { void ActivateCompleted(IActOp op); }
[ComImport, Guid("94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface IAgile { }

[ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface IAudioClient {
  void Initialize(int share, uint flags, long duration, long period, ref WaveFmt fmt, IntPtr session);
  void GetBufferSize(out uint n);
  void GetStreamLatency(out long n);
  void GetCurrentPadding(out uint n);
  void IsFormatSupported(int share, IntPtr fmt, out IntPtr closest);
  void GetMixFormat(out IntPtr fmt);
  void GetDevicePeriod(out long a, out long b);
  void Start();
  void Stop();
  void Reset();
  void SetEventHandle(IntPtr h);
  void GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object o);
}
[ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface ICapture {
  void GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong pos, out ulong qpc);
  void ReleaseBuffer(uint frames);
  void GetNextPacketSize(out uint frames);
}

public class Handler : IActHandler, IAgile {
  public ManualResetEvent Done = new ManualResetEvent(false);
  public void ActivateCompleted(IActOp op) { Done.Set(); }
}

public static class Loopback {
  [DllImport("Mmdevapi.dll", PreserveSig = false)]
  static extern void ActivateAudioInterfaceAsync([MarshalAs(UnmanagedType.LPWStr)] string path, ref Guid iid, ref PropVar p, IActHandler h, out IActOp op);

  public static void Run(uint pid) {
    ActParams a = new ActParams(); a.Type = 1; a.Pid = pid; a.Mode = 0;
    PropVar v = new PropVar(); v.vt = 65; v.cb = (uint)Marshal.SizeOf(a); v.data = Marshal.AllocHGlobal((int)v.cb);
    Marshal.StructureToPtr(a, v.data, false);
    Guid iid = typeof(IAudioClient).GUID;
    Handler h = new Handler(); IActOp op;
    ActivateAudioInterfaceAsync("VAD\\Process_Loopback", ref iid, ref v, h, out op);
    h.Done.WaitOne();
    int hr; object o; op.GetActivateResult(out hr, out o);
    Marshal.ThrowExceptionForHR(hr);
    IAudioClient client = (IAudioClient)o;
    WaveFmt f = new WaveFmt(); f.tag = 1; f.ch = 2; f.rate = 48000; f.bits = 16; f.align = 4; f.bytes = 192000;
    client.Initialize(0, 0x80060000, 2000000, 0, ref f, IntPtr.Zero);
    AutoResetEvent ready = new AutoResetEvent(false);
    client.SetEventHandle(ready.SafeWaitHandle.DangerousGetHandle());
    Guid cid = typeof(ICapture).GUID; object c; client.GetService(ref cid, out c);
    ICapture cap = (ICapture)c;
    Stream stdout = Console.OpenStandardOutput();
    client.Start();
    Console.Error.WriteLine("MSG Playing Spotify into voice chat");
    while (true) {
      ready.WaitOne(100);
      uint next; cap.GetNextPacketSize(out next);
      while (next > 0) {
        IntPtr data; uint frames, flags; ulong pos, qpc;
        cap.GetBuffer(out data, out frames, out flags, out pos, out qpc);
        byte[] buf = new byte[frames * 4];
        if ((flags & 2) == 0) Marshal.Copy(data, buf, 0, buf.Length);
        cap.ReleaseBuffer(frames);
        stdout.Write(buf, 0, buf.Length);
        stdout.Flush();
        cap.GetNextPacketSize(out next);
      }
    }
  }
}
'@
try {
  Add-Type -TypeDefinition $code
  $all = @(Get-CimInstance Win32_Process -Filter "Name='Spotify.exe'")
  if ($all.Count -eq 0) { [Console]::Error.WriteLine('MSG Open Spotify first, then /music on'); exit 1 }
  $ids = $all | ForEach-Object { $_.ProcessId }
  $root = $all | Where-Object { $ids -notcontains $_.ParentProcessId } | Select-Object -First 1
  [Loopback]::Run([uint32]$root.ProcessId)
} catch {
  [Console]::Error.WriteLine("MSG Capture failed: $($_.Exception.Message)")
  exit 1
}
