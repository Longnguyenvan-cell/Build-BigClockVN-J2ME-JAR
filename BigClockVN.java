import java.io.InputStream;
import java.util.Calendar;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.midlet.MIDlet;

public class BigClockVN extends MIDlet implements Runnable {
    private ClockCanvas canvas;
    private volatile boolean running = true;
    private volatile boolean soundOn = true;
    private volatile boolean speaking = false;
    private int intervalMin = 15; // 15, 30, or 60
    private int lastSpokenKey = -1;
    private Thread timerThread;

    protected void startApp() {
        if (canvas == null) {
            canvas = new ClockCanvas();
        }
        Display.getDisplay(this).setCurrent(canvas);
        if (timerThread == null) {
            running = true;
            timerThread = new Thread(this);
            timerThread.start();
        }
    }

    protected void pauseApp() {
    }

    protected void destroyApp(boolean unconditional) {
        running = false;
    }

    public void run() {
        while (running) {
            try {
                Calendar cal = Calendar.getInstance();
                int h = cal.get(Calendar.HOUR_OF_DAY);
                int m = cal.get(Calendar.MINUTE);
                int s = cal.get(Calendar.SECOND);

                if (canvas != null) {
                    canvas.updateTime(h, m, s);
                    canvas.repaint();
                }

                if (soundOn && !speaking && s <= 2) {
                    if (m % intervalMin == 0) {
                        int key = h * 60 + m;
                        if (key != lastSpokenKey) {
                            lastSpokenKey = key;
                            speakTimeAsync(h, m);
                        }
                    }
                }
                Thread.sleep(500);
            } catch (Exception ignored) {
            }
        }
    }

    private void speakTimeAsync(final int h, final int m) {
        if (speaking) return;
        speaking = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    String hs = (h < 10 ? "0" : "") + h;
                    String[] clips;
                    if (m == 15 || m == 30 || m == 45) {
                        clips = new String[] {
                            "/wav_8k/prefix_bay_gio_la.wav",
                            "/wav_8k/h" + hs + ".wav",
                            "/wav_8k/m" + m + ".wav"
                        };
                    } else {
                        clips = new String[] {
                            "/wav_8k/prefix_bay_gio_la.wav",
                            "/wav_8k/h" + hs + ".wav"
                        };
                    }
                    playSequence(clips);
                } finally {
                    speaking = false;
                }
            }
        }).start();
    }

    private void playSequence(String[] paths) {
        Player[] players = new Player[paths.length];
        InputStream[] streams = new InputStream[paths.length];
        boolean preloadOk = true;

        try {
            // Try preloading all clips so transitions have minimal gap
            for (int i = 0; i < paths.length; i++) {
                streams[i] = getClass().getResourceAsStream(paths[i]);
                if (streams[i] == null) continue;
                players[i] = Manager.createPlayer(streams[i], "audio/x-wav");
                players[i].realize();
                players[i].prefetch();
            }
        } catch (Exception e) {
            preloadOk = false;
        }

        if (preloadOk) {
            try {
                for (int i = 0; i < players.length && running; i++) {
                    Player p = players[i];
                    if (p == null) continue;
                    p.start();
                    waitPlayerDone(p);
                }
            } catch (Exception ignored) {
            } finally {
                for (int i = 0; i < players.length; i++) {
                    closeQuietly(players[i], streams[i]);
                }
            }
        } else {
            for (int i = 0; i < players.length; i++) {
                closeQuietly(players[i], streams[i]);
            }
            // Fallback for older feature phones that allow only 1 active Player
            for (int i = 0; i < paths.length && running; i++) {
                playSingle(paths[i]);
            }
        }
    }

    private void playSingle(String path) {
        Player p = null;
        InputStream is = null;
        try {
            is = getClass().getResourceAsStream(path);
            if (is == null) return;
            p = Manager.createPlayer(is, "audio/x-wav");
            p.realize();
            p.prefetch();
            p.start();
            waitPlayerDone(p);
        } catch (Exception ignored) {
        } finally {
            closeQuietly(p, is);
        }
    }

    private void waitPlayerDone(Player p) throws InterruptedException {
        long maxWait = 4500;
        long waited = 0;
        while (p.getState() == Player.STARTED && waited < maxWait && running) {
            Thread.sleep(20);
            waited += 20;
        }
    }

    private void closeQuietly(Player p, InputStream is) {
        try { if (p != null) { p.stop(); p.close(); } } catch (Exception ignored) {}
        try { if (is != null) is.close(); } catch (Exception ignored) {}
    }

    // 7-segment bitmask: a(1), b(2), c(4), d(8), e(16), f(32), g(64)
    private static final int[] SEG_MAP = {
        63,  // 0
        6,   // 1
        91,  // 2
        79,  // 3
        102, // 4
        109, // 5
        125, // 6
        7,   // 7
        127, // 8
        111  // 9
    };

    class ClockCanvas extends Canvas {
        private int hour, min, sec;
        private Font infoFont = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);

        ClockCanvas() {
            setFullScreenMode(true);
        }

        void updateTime(int h, int m, int s) {
            this.hour = h;
            this.min = m;
            this.sec = s;
        }

        private void drawDigit(Graphics g, int d, int x, int y, int dw, int dh, int t) {
            int mask = SEG_MAP[d];
            int half = dh / 2;
            if ((mask & 1) != 0)  g.fillRect(x + t, y, dw - 2 * t, t);                  // a
            if ((mask & 2) != 0)  g.fillRect(x + dw - t, y + t, t, half - t - t / 2);   // b
            if ((mask & 4) != 0)  g.fillRect(x + dw - t, y + half + t / 2, t, dh - half - t - t / 2); // c
            if ((mask & 8) != 0)  g.fillRect(x + t, y + dh - t, dw - 2 * t, t);         // d
            if ((mask & 16) != 0) g.fillRect(x, y + half + t / 2, t, dh - half - t - t / 2); // e
            if ((mask & 32) != 0) g.fillRect(x, y + t, t, half - t - t / 2);            // f
            if ((mask & 64) != 0) g.fillRect(x + t, y + half - t / 2, dw - 2 * t, t);   // g
        }

        protected void paint(Graphics g) {
            int w = getWidth();
            int h = getHeight();
            g.setColor(0x000000);
            g.fillRect(0, 0, w, h);

            int padX = w / 20;
            if (padX < 4) padX = 4;
            int availW = w - padX * 2;
            int gap = availW / 32;
            if (gap < 2) gap = 2;
            int colonW = availW / 14;
            if (colonW < 6) colonW = 6;
            int dw = (availW - gap * 4 - colonW) / 4;
            int dh = dw * 19 / 10;
            int maxH = h - infoFont.getHeight() * 2 - 16;
            if (dh > maxH) {
                dh = maxH;
                dw = dh * 10 / 19;
            }
            int t = dw / 5;
            if (t < 3) t = 3;

            int totalW = dw * 4 + gap * 4 + colonW;
            int startX = (w - totalW) / 2;
            int startY = (h - infoFont.getHeight() * 2 - 8 - dh) / 2;
            if (startY < 6) startY = 6;

            g.setColor(0x00FF66);
            int d0 = hour / 10;
            int d1 = hour % 10;
            int d2 = min / 10;
            int d3 = min % 10;

            int x = startX;
            drawDigit(g, d0, x, startY, dw, dh, t); x += dw + gap;
            drawDigit(g, d1, x, startY, dw, dh, t); x += dw + gap;

            if ((sec % 2) == 0) {
                int dot = t;
                int cx = x + (colonW - dot) / 2;
                g.fillRect(cx, startY + dh / 3 - dot / 2, dot, dot);
                g.fillRect(cx, startY + (dh * 2) / 3 - dot / 2, dot, dot);
            }
            x += colonW + gap;

            drawDigit(g, d2, x, startY, dw, dh, t); x += dw + gap;
            drawDigit(g, d3, x, startY, dw, dh, t);

            g.setFont(infoFont);
            String st = "Am:" + (soundOn ? "BAT" : "TAT") + "  Chu ky:" + intervalMin + "p";
            g.setColor(0xCCCCCC);
            g.drawString(st, w / 2, h - infoFont.getHeight() * 2 - 4, Graphics.TOP | Graphics.HCENTER);
            g.drawString("4:Am  5:Doc  0:Chu ky", w / 2, h - infoFont.getHeight() - 1, Graphics.TOP | Graphics.HCENTER);
        }

        protected void keyPressed(int keyCode) {
            if (keyCode == KEY_NUM4) {
                soundOn = !soundOn;
                repaint();
            } else if (keyCode == KEY_NUM5) {
                speakTimeAsync(hour, min);
            } else if (keyCode == KEY_NUM0) {
                if (intervalMin == 60) intervalMin = 30;
                else if (intervalMin == 30) intervalMin = 15;
                else intervalMin = 60;
                repaint();
            }
        }
    }
}
