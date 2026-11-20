package astro.galaxy;

import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.lang.reflect.Field;
import java.util.Random;
import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.SwingUtilities;

/** Exports desktop initial conditions and compares numerical traces to the original canvas. */
public final class OrbitReference extends JanusCanvas {
    private static final double ORIGINAL_DATE = JanusCanvas.startDate;
    @Override public void paint(Graphics graphics) {}

    private static Janus load(String name, String method, String count, boolean variable, Random random) {
        random.setSeed(524L);
        Data3d.M = Data3d.N = Data3d.K = 0;
        Data3d.startDate = JanusCanvas.startDate = ORIGINAL_DATE;
        Janus app = new Janus();
        app.init();
        app.cc = new OrbitReference();
        app.SELECTION.setSelectedItem(name);
        app.INTEGRATOR.addItem("Animate Only");
        app.INTEGRATOR.setSelectedItem(method);
        if (!count.isEmpty()) app.N.setText(count);
        if (variable) app.steplength = app.cc.VARIABLE;
        app.actionPerformed(new ActionEvent(app.START, ActionEvent.ACTION_PERFORMED, "Start"));
        app.cc.timer.stop();
        return app;
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String bodies(JanusCanvas canvas) {
        StringJoiner result = new StringJoiner(",", "[", "]");
        for (Body3d body : canvas.p) {
            int rgb = body.col == null ? -1 : body.col.getRGB() & 0xFFFFFF;
            result.add("[" + body.m + "," + body.rad + "," + body.rad0 + "," + body.J2
                + "," + rgb + "," + quote(body.name) + "," + body.x + "," + body.y + "," + body.z
                + "," + body.vx + "," + body.vy + "," + body.vz + "]");
        }
        return result.toString();
    }

    private static void catalog(Random random, AtomicLong state, String[] args) {
        Janus choices = new Janus();
        choices.init();
        StringJoiner scenarios = new StringJoiner(",", "[", "]");
        for (int i = 1; i < choices.SELECTION.getItemCount(); i++) {
            String name = (String) choices.SELECTION.getItemAt(i);
            if (args.length > 1 && !name.equals(args[1])) continue;
            String count = args.length > 2 ? args[2] : "";
            var canvas = load(name, "Animate Only", count, false, random).cc;
            scenarios.add("{\"name\":" + quote(name) + ",\"dt\":" + canvas.dt0
                + ",\"warp\":" + canvas.warp + ",\"center\":" + canvas.j0 + ",\"zoom\":" + canvas.zoom
                + ",\"randomWalk\":" + canvas.randwalk + ",\"date\":" + JanusCanvas.startDate
                + ",\"seedState\":" + state.get()
                + ",\"bodies\":" + bodies(canvas) + "}");
        }
        System.out.println(scenarios);
    }

    private static void trace(String[] args, Random random) {
        JanusCanvas canvas = load(args[1], args[2], args[3], Boolean.parseBoolean(args[4]), random).cc;
        StringJoiner trace = new StringJoiner(",", "[", "]");
        int previous = 0;
        for (int k = 5; k < args.length; k++) {
            int step = Integer.parseInt(args[k]);
            if (step > previous) {
                canvas.warp = step - previous;
                canvas.actionPerformed(null);
            }
            StringJoiner derivatives = new StringJoiner(",", "[", "]");
            for (var body : canvas.p) {
                derivatives.add("[" + body.ax + "," + body.ay + "," + body.az
                    + "," + body.jx + "," + body.jy + "," + body.jz + "]");
            }
            trace.add("[" + step + "," + canvas.t + "," + canvas.theta
                + "," + bodies(canvas) + "," + derivatives + "]");
            previous = step;
        }
        System.out.println(trace);
    }

    public static void main(String[] args) throws ReflectiveOperationException, InterruptedException {
        Field field = Class.forName("java.lang.Math$RandomNumberGeneratorHolder")
            .getDeclaredField("randomNumberGenerator");
        field.setAccessible(true);
        Random random = (Random) field.get(null);
        Field seedField = Random.class.getDeclaredField("seed");
        seedField.setAccessible(true);
        AtomicLong state = (AtomicLong) seedField.get(random);
        SwingUtilities.invokeAndWait(() -> {
            if (args[0].equals("catalog")) catalog(random, state, args);
            else trace(args, random);
        });
        System.exit(0);
    }
}
