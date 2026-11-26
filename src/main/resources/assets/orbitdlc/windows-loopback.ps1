$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
Add-Type -TypeDefinition @'
using System;
using System.Globalization;
using System.Runtime.InteropServices;
using System.Threading;

public static class OrbitLoopback {
    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
    private class DeviceEnumerator { }

    [ComImport, InterfaceType(ComInterfaceType.InterfaceIsIUnknown), Guid("A95664D2-9614-4F35-A746-DE8DB63617E6")]
    private interface IDeviceEnumerator {
        void EnumAudioEndpoints(int flow, uint states, out IntPtr result);
        void GetDefaultAudioEndpoint(int flow, int role, out IDevice device);
    }

    [ComImport, InterfaceType(ComInterfaceType.InterfaceIsIUnknown), Guid("D666063F-1587-4E43-81F1-B948E807363F")]
    private interface IDevice {
        void Activate(ref Guid requested, uint context, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object result);
    }

    [ComImport, InterfaceType(ComInterfaceType.InterfaceIsIUnknown), Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2")]
    private interface IAudioClient {
        void Initialize(int shareMode, uint flags, long duration, long periodicity, IntPtr format, IntPtr session);
        void GetBufferSize(out uint size);
        void GetStreamLatency(out long latency);
        void GetCurrentPadding(out uint frames);
        void IsFormatSupported(int shareMode, IntPtr format, out IntPtr closest);
        void GetMixFormat(out IntPtr format);
        void GetDevicePeriod(out long normal, out long minimum);
        void Start();
        void Stop();
        void Reset();
        void SetEventHandle(IntPtr handle);
        void GetService(ref Guid requested, [MarshalAs(UnmanagedType.IUnknown)] out object result);
    }

    [ComImport, InterfaceType(ComInterfaceType.InterfaceIsIUnknown), Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317")]
    private interface ICaptureClient {
        void GetBuffer(out IntPtr samples, out uint frames, out uint flags, out ulong devicePosition, out ulong clock);
        void ReleaseBuffer(uint frames);
        void GetNextPacketSize(out uint frames);
    }

    private static double Sample(byte[] bytes, int offset, bool ieee, int bits) {
        if (ieee) return BitConverter.ToSingle(bytes, offset);
        if (bits == 16) return BitConverter.ToInt16(bytes, offset) / 32768.0;
        if (bits == 32) return BitConverter.ToInt32(bytes, offset) / 2147483648.0;
        int value = bytes[offset] | (bytes[offset + 1] << 8) | (bytes[offset + 2] << 16);
        return (value << 8) / 2147483648.0;
    }

    public static void Run() {
        IDeviceEnumerator enumerator = (IDeviceEnumerator)new DeviceEnumerator();
        IDevice device = null;
        IAudioClient client = null;
        ICaptureClient capture = null;
        IntPtr format = IntPtr.Zero;
        bool started = false;
        try {
            enumerator.GetDefaultAudioEndpoint(0, 1, out device);
            Guid audioId = typeof(IAudioClient).GUID;
            object handle;
            device.Activate(ref audioId, 23, IntPtr.Zero, out handle);
            client = (IAudioClient)handle;
            client.GetMixFormat(out format);
            int tag = (ushort)Marshal.ReadInt16(format, 0);
            int channels = (ushort)Marshal.ReadInt16(format, 2);
            int rate = Marshal.ReadInt32(format, 4);
            int stride = (ushort)Marshal.ReadInt16(format, 12);
            int bits = (ushort)Marshal.ReadInt16(format, 14);
            if (tag == 65534) tag = (ushort)Marshal.ReadInt16(format, 24);
            bool ieee = tag == 3 && bits == 32;
            if ((!ieee && !(tag == 1 && (bits == 16 || bits == 24 || bits == 32))) ||
                    channels < 1 || rate < 1 || stride < channels * (bits / 8)) {
                throw new NotSupportedException("Unsupported default audio format");
            }
            client.Initialize(0, 0x00020000, 1000000, 0, format, IntPtr.Zero);
            Guid captureId = typeof(ICaptureClient).GUID;
            client.GetService(ref captureId, out handle);
            capture = (ICaptureClient)handle;
            client.Start();
            started = true;
            var clock = System.Diagnostics.Stopwatch.StartNew();
            long nextSend = 0;
            double bass = 0, bassEnergy = 0, energy = 0;
            double coefficient = 1 - Math.Exp(-2 * Math.PI * 125 / rate);
            int count = 0;
            byte[] bytes = new byte[0];
            while (true) {
                uint size;
                capture.GetNextPacketSize(out size);
                while (size > 0) {
                    IntPtr data;
                    uint frames, flags;
                    ulong position, stamp;
                    capture.GetBuffer(out data, out frames, out flags, out position, out stamp);
                    try {
                        bool silent = (flags & 2) != 0;
                        if (!silent) {
                            int length = checked((int)frames * stride);
                            if (bytes.Length < length) bytes = new byte[length];
                            Marshal.Copy(data, bytes, 0, length);
                        }
                        for (int frame = 0; frame < frames; frame++) {
                            double mono = 0;
                            if (!silent) {
                                for (int ch = 0; ch < channels; ch++) {
                                    mono += Sample(bytes, frame * stride + ch * (bits / 8), ieee, bits);
                                }
                                mono /= channels;
                                if (double.IsNaN(mono) || double.IsInfinity(mono)) mono = 0;
                            }
                            bass += (mono - bass) * coefficient;
                            bassEnergy += bass * bass;
                            energy += mono * mono;
                        }
                        count += (int)frames;
                    } finally { capture.ReleaseBuffer(frames); }
                    capture.GetNextPacketSize(out size);
                }
                if (clock.ElapsedMilliseconds >= nextSend) {
                    Console.WriteLine(string.Format(CultureInfo.InvariantCulture, "{0:F6},{1:F6}",
                        count == 0 ? 0 : Math.Sqrt(bassEnergy / count), count == 0 ? 0 : Math.Sqrt(energy / count)));
                    nextSend = clock.ElapsedMilliseconds + 22;
                    count = 0;
                    bassEnergy = energy = 0;
                }
                Thread.Sleep(10);
            }
        } finally {
            if (started) { try { client.Stop(); } catch (COMException) { } }
            if (format != IntPtr.Zero) Marshal.FreeCoTaskMem(format);
            if (capture != null) Marshal.ReleaseComObject(capture);
            if (client != null) Marshal.ReleaseComObject(client);
            if (device != null) Marshal.ReleaseComObject(device);
            Marshal.ReleaseComObject(enumerator);
        }
    }
}
'@
[OrbitLoopback]::Run()
