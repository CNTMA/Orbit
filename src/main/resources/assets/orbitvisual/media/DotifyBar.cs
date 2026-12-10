using System;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading.Tasks;
using System.Windows.Automation;

// Dotify 2.4 exposes track identity via SMTC but does not publish seeks there.
// Measure only the fill boundary on the mini-player's own window.
public sealed class DotifyBar {
    public sealed class Reading {
        public double Fraction;
        public int Width;
        public long Measured;
    }

    private struct Rect { public int Left, Top, Right, Bottom; }
    private delegate bool WindowVisitor(IntPtr hwnd, IntPtr param);
    [DllImport("user32.dll")] private static extern bool EnumWindows(WindowVisitor visitor, IntPtr param);
    [DllImport("user32.dll")] private static extern uint GetWindowThreadProcessId(IntPtr hwnd, out uint pid);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] private static extern int GetClassName(IntPtr hwnd, StringBuilder name, int max);
    [DllImport("user32.dll")] private static extern bool GetWindowRect(IntPtr hwnd, out Rect rect);
    [DllImport("user32.dll")] private static extern bool IsIconic(IntPtr hwnd);
    [DllImport("user32.dll")] private static extern bool IsWindowVisible(IntPtr hwnd);
    [DllImport("user32.dll")] private static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] private static extern IntPtr SetThreadDpiAwarenessContext(IntPtr context);
    [DllImport("user32.dll")] private static extern bool PrintWindow(IntPtr hwnd, IntPtr dc, uint flags);
    [DllImport("gdi32.dll")] private static extern int IntersectClipRect(IntPtr dc, int left, int top, int right, int bottom);

    private AutomationElement bar;
    private IntPtr hwnd;
    private long nextSearch;
    private Task<Reading> work;
    private string workTrack;
    private Bitmap surface;
    private byte[] scanlines;
    private long nextRead;

    public Reading Poll(string track) {
        Reading result = null;
        if (work != null) {
            if (!work.IsCompleted) return null;
            if (work.Status == TaskStatus.RanToCompletion && workTrack == track) result = work.Result;
            work = null;
        }
        if (Stopwatch.GetTimestamp() >= nextRead) {
            workTrack = track;
            work = Task.Run(new Func<Reading>(Read));
        }
        return result;
    }

    private Reading Read() {
        IntPtr old = SetThreadDpiAwarenessContext(new IntPtr(-4));
        try {
            if (bar == null || !IsWindowVisible(hwnd) || IsIconic(hwnd)) {
                bar = null;
                if (surface != null) { surface.Dispose(); surface = null; }
                long now = Stopwatch.GetTimestamp();
                if (now < nextSearch) return null;
                nextSearch = now + Stopwatch.Frequency / 2;
                if (!FindBar()) return null;
            }
            var bounds = bar.Current.BoundingRectangle;
            Rect window;
            if (!GetWindowRect(hwnd, out window) || bounds.IsEmpty || bounds.Width < 160 || bounds.Height < 16) {
                bar = null;
                return null;
            }
            int x = (int)Math.Round(bounds.Left) - window.Left;
            int y = (int)Math.Round(bounds.Top + bounds.Height * .065) - window.Top;
            int w = (int)Math.Round(bounds.Width);
            int h = Math.Max(4, Math.Min(8, (int)Math.Round(bounds.Height * .09)));
            if (x < 0 || y < 0 || x + w > window.Right - window.Left + 1 || y + h > window.Bottom - window.Top
                    || x + w > 8192 || y + h > 4320) return null;
            nextRead = Stopwatch.GetTimestamp() + (GetForegroundWindow() == hwnd ? 0 : Stopwatch.Frequency / 3);
            // PrintWindow paints in window coordinates even on composited WebViews.
            // Clip in that coordinate system, then read only the bar's scanlines.
            if (surface == null || surface.Width != x + w || surface.Height != y + h) {
                if (surface != null) surface.Dispose();
                surface = new Bitmap(x + w, y + h, PixelFormat.Format32bppRgb);
            }
            using (var graphics = Graphics.FromImage(surface)) {
                var dc = graphics.GetHdc();
                try {
                    if (IntersectClipRect(dc, x, y, x + w, y + h) <= 1 || !PrintWindow(hwnd, dc, 2)) return null;
                } finally { graphics.ReleaseHdc(dc); }
            }
            var data = surface.LockBits(new Rectangle(x, y, w, h), ImageLockMode.ReadOnly, PixelFormat.Format32bppRgb);
            try {
                if (scanlines == null || scanlines.Length != w * 4 * h) scanlines = new byte[w * 4 * h];
                for (int row = 0; row < h; row++)
                    Marshal.Copy(IntPtr.Add(data.Scan0, row * data.Stride), scanlines, row * w * 4, w * 4);
                int edge = Edge(scanlines, w * 4, w, h, (int)(bounds.Height * .34));
                return edge < 0 ? null : new Reading { Fraction = (double)edge / w, Width = w,
                    Measured = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() };
            } finally { surface.UnlockBits(data); }
        } catch { bar = null; return null; }
        finally { if (old != IntPtr.Zero) SetThreadDpiAwarenessContext(old); }
    }

    private bool FindBar() {
        var players = Process.GetProcessesByName("dotify");
        try {
            IntPtr found = IntPtr.Zero;
            EnumWindows(delegate(IntPtr handle, IntPtr unused) {
                if (!IsWindowVisible(handle) || IsIconic(handle)) return true;
                uint pid;
                GetWindowThreadProcessId(handle, out pid);
                if (!Array.Exists(players, p => p.Id == pid)) return true;
                var name = new StringBuilder(64);
                GetClassName(handle, name, name.Capacity);
                if (name.ToString() != "Tauri Window") return true;
                try {
                    var root = AutomationElement.FromHandle(handle);
                    var condition = new PropertyCondition(AutomationElement.ControlTypeProperty, ControlType.Group);
                    var cache = new CacheRequest();
                    cache.Add(AutomationElement.ClassNameProperty);
                    using (cache.Activate()) {
                        foreach (AutomationElement group in root.FindAll(TreeScope.Descendants, condition)) {
                            if (Array.IndexOf(group.Cached.ClassName.Split(' '), "mini-player-wrapper") < 0) continue;
                            bar = group;
                            found = handle;
                            return false;
                        }
                    }
                } catch (ElementNotAvailableException) { }
                  catch (COMException) { }
                return true;
            }, IntPtr.Zero);
            hwnd = found;
            return bar != null;
        } finally { foreach (var p in players) p.Dispose(); }
    }

    private static int Edge(byte[] pixels, int stride, int width, int height, int margin) {
        // A fill edge is vertical across the entire strip. Reject icons, rounded
        // corners, soft gradients and strips with multiple competing hard edges.
        int best = 0, second = 0, at = -1;
        for (int x = Math.Max(3, margin); x < width - Math.Max(3, margin); x++) {
            int min = int.MaxValue, direction = 0;
            for (int y = 0; y < height; y++) {
                int i = y * stride + x * 4;
                int b = pixels[i-4] - pixels[i], g = pixels[i-3] - pixels[i+1], r = pixels[i-2] - pixels[i+2];
                int sum = b + 2*g + r;
                if (y == 0) direction = Math.Sign(sum);
                if (Math.Sign(sum) != direction) { min = 0; break; }
                min = Math.Min(min, Math.Abs(sum));
            }
            if (min > best) { if (x - at > 2) second = best; best = min; at = x; }
            else if (x - at > 2) second = Math.Max(second, min);
        }
        return best >= 18 && best > second * 1.35 ? at : -1;
    }
}
