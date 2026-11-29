package com.tphat.audio;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Đồng bộ app nhạc đang phát trên Windows (Spotify, trình duyệt, Apple Music...) qua
 * Windows Media Control (GlobalSystemMediaTransportControls) bằng PowerShell có sẵn trong Windows:
 * đọc tên bài, ca sĩ, ảnh bìa, thời gian và điều khiển phát / dừng / chuyển bài.
 * Không có tác dụng trên macOS, Linux, điện thoại.
 */
public final class ExternalMedia {
    public static volatile boolean running;
    public static volatile String title = "", artist = "", app = "", coverPath = "";
    public static volatile boolean playing;
    public static volatile long posMs, durMs, updatedAt;
    public static volatile String error = "";
    public static volatile int version;

    private static Process proc;
    private static Thread reader;

    private ExternalMedia() {}

    public static boolean supported() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** Có bài đang mở ở app ngoài (cập nhật trong 5 giây gần nhất). */
    public static boolean hasSession() {
        return running && !title.isEmpty() && System.currentTimeMillis() - updatedAt < 5000;
    }

    /** Vị trí ngoại suy (PowerShell chỉ báo mỗi giây). */
    public static long position() {
        long p = posMs;
        if (playing) p += Math.min(1500, System.currentTimeMillis() - updatedAt);
        return durMs > 0 ? Math.min(p, durMs) : p;
    }

    public static Track asTrack() {
        Track t = new Track("ext:" + Integer.toHexString((title + "|" + artist).hashCode()), title, artist, (int) (durMs / 1000));
        return t;
    }

    public static synchronized void start() {
        if (running || !supported()) return;
        try {
            Path ps = Files.createTempFile("tphat_media", ".ps1");
            Files.writeString(ps, POLL_SCRIPT, StandardCharsets.UTF_8);
            ps.toFile().deleteOnExit();
            proc = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", ps.toString())
                    .redirectErrorStream(true).start();
            running = true;
            error = "";
            reader = new Thread(() -> readLoop(proc), "TPhat-ExtMedia");
            reader.setDaemon(true);
            reader.start();
        } catch (Exception e) {
            error = "Không chạy được PowerShell: " + e.getMessage();
            running = false;
        }
        version++;
    }

    public static synchronized void stop() {
        running = false;
        if (proc != null) proc.destroy();
        proc = null;
        title = artist = app = "";
        version++;
    }

    private static void readLoop(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null && running) {
                line = line.trim();
                if (!line.startsWith("{")) continue;
                apply(line);
            }
        } catch (Exception ignored) {
        }
        running = false;
        version++;
    }

    static void apply(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            String nt = str(o, "t"), na = str(o, "a");
            boolean changed = !nt.equals(title) || !na.equals(artist);
            title = nt;
            artist = na;
            app = prettyApp(str(o, "app"));
            playing = "Playing".equalsIgnoreCase(str(o, "s")) || "4".equals(str(o, "s"));
            posMs = (long) (num(o, "p") * 1000);
            durMs = (long) (num(o, "d") * 1000);
            String c = str(o, "c");
            if (!c.isEmpty()) coverPath = c;
            updatedAt = System.currentTimeMillis();
            if (changed) version++;
        } catch (Exception ignored) {
        }
    }

    static String prettyApp(String id) {
        String l = id.toLowerCase(Locale.ROOT);
        if (l.contains("spotify")) return "Spotify";
        if (l.contains("chrome")) return "Chrome";
        if (l.contains("msedge") || l.contains("edge")) return "Edge";
        if (l.contains("firefox")) return "Firefox";
        if (l.contains("opera")) return "Opera";
        if (l.contains("zunemusic") || l.contains("music")) return "Media Player";
        return id.isEmpty() ? "" : id;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static double num(JsonObject o, String k) {
        try {
            return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- điều khiển ----------
    public static void toggle() { command("TryTogglePlayPauseAsync"); }
    public static void next() { command("TrySkipNextAsync"); }
    public static void prev() { command("TrySkipPreviousAsync"); }

    private static void command(String method) {
        if (!supported()) return;
        if ("TryTogglePlayPauseAsync".equals(method)) playing = !playing;
        Thread t = new Thread(() -> {
            try {
                String script = PRELUDE + "$s=$mgr.GetCurrentSession(); if($s){ Await ($s." + method + "()) ([bool]) | Out-Null }";
                new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script)
                        .redirectErrorStream(true).start().waitFor();
            } catch (Exception ignored) {
            }
        }, "TPhat-ExtCmd");
        t.setDaemon(true);
        t.start();
    }

    private static final String PRELUDE = String.join("\n",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | ? { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
            "Function Await($WinRtTask, $ResultType) { $t = $asTaskGeneric.MakeGenericMethod($ResultType).Invoke($null, @($WinRtTask)); $t.Wait(-1) | Out-Null; $t.Result }",
            "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime] | Out-Null",
            "$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])",
            "");

    private static final String POLL_SCRIPT = PRELUDE + String.join("\n",
            "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8",
            "$last = ''",
            "$cover = Join-Path $env:TEMP 'tphat_ext_cover.jpg'",
            "while ($true) {",
            "  try {",
            "    $s = $mgr.GetCurrentSession()",
            "    if ($s) {",
            "      $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])",
            "      $i = $s.GetPlaybackInfo(); $tl = $s.GetTimelineProperties()",
            "      $key = $p.Title + '|' + $p.Artist; $c = ''",
            "      if ($key -ne $last -and $p.Thumbnail) {",
            "        try {",
            "          [Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime] | Out-Null",
            "          $st = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])",
            "          $ns = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($st)",
            "          $fs = [System.IO.File]::Create($cover); $ns.CopyTo($fs); $fs.Close(); $ns.Close()",
            "          $c = $cover + '?' + [DateTime]::Now.Ticks",
            "        } catch {}",
            "        $last = $key",
            "      }",
            "      $o = [ordered]@{ t = $p.Title; a = $p.Artist; app = $s.SourceAppUserModelId; s = [string]$i.PlaybackStatus;",
            "        p = $tl.Position.TotalSeconds; d = $tl.EndTime.TotalSeconds; c = $c }",
            "      Write-Output ($o | ConvertTo-Json -Compress)",
            "    } else { Write-Output '{\"t\":\"\",\"a\":\"\"}' }",
            "  } catch { }",
            "  Start-Sleep -Milliseconds 1000",
            "}",
            "");
}
