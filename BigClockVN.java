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
    private int intervalMin = 15; // Mac dinh tu doc moi 15p (00, 15, 30, 45)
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
                    playRes("/wav_8k/prefix_bay_gio_la.wav");
                    String hs = (h < 10 ? "0" : "") + h;
                    playRes("/wav_8k/h" + hs + ".wav");
                    if (m == 15 || m == 30 || m == 45) {
                        playRes("/wav_8k/m" + m + ".wav");
                    }
                } finally {
                    speaking = false;
                }
            }
        }).start();
    }

    private void playRes(String path) {
        Player p = null;
        InputStream is = null;
        try {
            is = getClass().getResourceAsStream(path);
            if (is == null) return;
            p = Manager.createPlayer(is, "audio/x-wav");
            p.realize();
            p.prefetch();
            p.start();
            long maxWait = 4500;
            long waited = 0;
            while (p.getState() == Player.STARTED && waited < maxWait && running) {
                Thread.sleep(60);
                waited += 60;
            }
        } catch (Exception ignored) {
        } finally {
            try { if (p != null) { p.stop(); p.close(); } } catch (Exception ignored) {}
            try { if (is != null) is.close(); } catch (Exception ignored) {}
        }
    }

    private static final int[] SEG_MAP = {
        63, 6, 91, 79, 102, 109, 125, 7, 127, 111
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
            if ((mask & 1) != 0)  g.fillRect(x + t, y, dw - 2 * t, t);
            if ((mask & 2) != 0)  g.fillRect(x + dw - t, y + t, t, half - t - t / 2);
            if ((mask & 4) != 0)  g.fillRect(x + dw - t, y + half + t / 2, t, dh - half - t - t / 2);
            if ((mask & 8) != 0)  g.fillRect(x + t, y + dh - t, dw - 2 * t, t);
            if ((mask & 16) != 0) g.fillRect(x, y + half + t / 2, t, dh - half - t - t / 2);
            if ((mask & 32) != 0) g.fillRect(x, y + t, t, half - t - t / 2);
            if ((mask & 64) != 0) g.fillRect(x + t, y + half - t / 2, dw - 2 * t, t);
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
            int maxH = h - infoFont.getHeight() * 2 - 14;
            if (dh > maxH) {
                dh = maxH;
                dw = dh * 10 / 19;
            }
            int t = dw / 5;
            if (t < 3) t = 3;

            int totalW = dw * 4 + gap * 4 + colonW;
            int startX = (w - totalW) / 2;
            int startY = (h - dh - infoFont.getHeight() * 2) / 2;
            if (startY < 6) startY = 6;

            g.setColor(0x00FF66);
            int x = startX;
            drawDigit(g, hour / 10, x, startY, dw, dh, t); x += dw + gap;
            drawDigit(g, hour % 10, x, startY, dw, dh, t); x += dw + gap;

            if ((sec % 2) == 0) {
                int cx = x + (colonW - t) / 2;
                g.fillRect(cx, startY + dh / 3 - t / 2, t, t);
                g.fillRect(cx, startY + (dh * 2) / 3 - t / 2, t, t);
            }
            x += colonW + gap;

            drawDigit(g, min / 10, x, startY, dw, dh, t); x += dw + gap;
            drawDigit(g, min % 10, x, startY, dw, dh, t);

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
