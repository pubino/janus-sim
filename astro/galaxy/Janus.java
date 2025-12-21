package astro.galaxy;

import java.awt.*;
import java.awt.event.*;
// import java.awt.image.*;
// import java.util.*;
// import java.io.*;
import java.net.URI;
// import java.text.*;
import javax.swing.*;

import myutil.*;

public class Janus extends JPanel implements SimApp, ActionListener, WindowListener,
						ItemListener
{	
	JTextField DT;
	JTextField J0;
	JTextField WARP;
	JTextField N;

	JButton START;
	JButton PAUSEPLAY;
	JButton TRAIL;
	JButton ZOOMIN;
	JButton ZOOMOUT;
	JButton SHOWORIG;
	JComboBox SELECTION;
	JComboBox INTEGRATOR;
	JComboBox STEPLENGTH;

	// Menu item reference for syncing with button
	CheckboxMenuItem menuTrailsItem;

	JPanel cp1, cp2;
	JPanel tp;
	JPanel bp;
	JanusCanvas cc;

	double dt, dt_var=0.01, dt_fix;
	int j0;
	int warp, n;
	int integrator;
	int steplength;
	double zoom = 8;
	boolean showorig = false;
	int randwalk;
	final int ANIMATE=0;
	final int TRAPNEWT=1;
	final int MIDPOINT=2;
	final int RUNGEKUTTA=3;
	final int HERMITE=4;
	final int EULER=5;
	final int GASMODEL=6;
	final int FIXED=0;
	final int VARIABLE=1;

        public static void main(String[] args) {
                // Enable macOS screen menu bar
                System.setProperty("apple.laf.useScreenMenuBar", "true");
                System.setProperty("apple.awt.application.name", "Janus Simulator");

                Janus janus = new Janus();
                AppletFrame frame = new AppletFrame(janus, 1000, 1000);

                // Create macOS menu bar
                janus.setupMenuBar(frame);
        }

	public void init()
	{	
	    int j;

	    setFont(new Font("Courier", Font.BOLD, 12));
	    setBackground(Color.white);

	    DT = new JTextField(6);
	    J0 = new JTextField(6);
	    WARP = new JTextField(6);
	    N = new JTextField(6);
	    DT.setText("0.01");
	    J0.setText("2");
	    WARP.setText("500");
	    N.setText("7");

	    START   = new JButton("Start");
	    PAUSEPLAY = new JButton("Pause");
	    TRAIL = new JButton("Show Trails");
	    ZOOMIN = new JButton("+");
	    ZOOMOUT = new JButton("-");
	    SHOWORIG = new JButton("Orig");
	    SELECTION = new JComboBox();
	    SELECTION.addItem("--Select One--");
	    /*
	    SELECTION.addItem("LagrangeN");
	    SELECTION.addItem("FigureEight3");
	    SELECTION.addItem("Gaussian");
	    SELECTION.addItem("Random");
	    */
	    SELECTION.addItem("Solar System");
	    SELECTION.addItem("ephemeris Saturn's Moons");
	    SELECTION.addItem("ephemeris Epimetheus/Janus");
	    SELECTION.addItem("ephemeris Sun/Venus/Earth/Mars/2002AA29");
	    SELECTION.addItem("ideal Epimetheus/Janus");
	    SELECTION.addItem("Saturn's Inner Moons");
	    SELECTION.addItem("Janus and 5 others");
	    SELECTION.addItem("Janus and 19 others");
	    SELECTION.addItem("Janus and 99 others");
	    SELECTION.addItem("Saturn's rings");
	    SELECTION.addItem("Sun/Saturn/Epimetheus/Janus");
	    SELECTION.addItem("Ruptured Epimetheus/Janus");
	    SELECTION.addItem("Epimetheus/Janus separated");
	    SELECTION.addItem("Epimetheus/Janus at L4/L5");
	    SELECTION.addItem("Saturn/Janus");
	    SELECTION.addItem("Saturn/Janus/L5");
	    SELECTION.addItem("Dione/Helene");
	    SELECTION.addItem("Tethys/Telesto/Calypso");
	    SELECTION.addItem("perfect Saturn/Janus");
	    SELECTION.addItem("Jupiter/Saturn resonance");
	    SELECTION.addItem("Binary Star with Planet");
	    SELECTION.addItem("Big Mimas");

	    INTEGRATOR = new JComboBox();
	    INTEGRATOR.addItem("Midpoint (Leapfrog)");
	    INTEGRATOR.addItem("Hermite");
	    /*
	    INTEGRATOR.addItem("Hermite");
	    INTEGRATOR.addItem("Gas Model");
	    INTEGRATOR.addItem("Euler");
	    INTEGRATOR.addItem("RungeKutta4");
	    INTEGRATOR.addItem("TrapNewt");
	    INTEGRATOR.addItem("Animate Only");
	    */

	    STEPLENGTH = new JComboBox();
	    STEPLENGTH.addItem("Fixed");
	    STEPLENGTH.addItem("Variable");

	    START.addActionListener( this );
	    PAUSEPLAY.addActionListener( this );
	    TRAIL.addActionListener( this );
	    DT.addActionListener( this );
	    J0.addActionListener( this );
	    WARP.addActionListener( this );
	    N.addActionListener( this );
	    ZOOMIN.addActionListener( this );
	    ZOOMOUT.addActionListener( this );
	    SHOWORIG.addActionListener( this );
	    SELECTION.addItemListener( this );
	    INTEGRATOR.addItemListener( this );
	    STEPLENGTH.addItemListener( this );

	    // Disable buttons initially until a valid instance is selected
	    START.setEnabled(false);
	    PAUSEPLAY.setEnabled(false);
	    TRAIL.setEnabled(false);
	    ZOOMIN.setEnabled(false);
	    ZOOMOUT.setEnabled(false);
	    SHOWORIG.setEnabled(false);

	    START.setToolTipText("Start the simulation");
	    PAUSEPLAY.setToolTipText("Pause/Play the simulation");
	    TRAIL.setToolTipText("Show/Hide historical trails");
	    ZOOMIN.setToolTipText("Zoom in");
	    ZOOMOUT.setToolTipText("Zoom out");
	    SHOWORIG.setToolTipText("Show original trajectories");
	    DT.setToolTipText("Integrator's time step.  It's dangerous to make this too large.");
	    WARP.setToolTipText("Number of time steps between screen redraws.  Big numbers speed up simulation without degrading precision.");
	    N.setToolTipText("Number of bodies to simulate.  Bodies are numbered 0..n-1.");
	    J0.setToolTipText("Specifies body to center.  Body 0 is always held to the x-axis.");

	    cp1 = new JPanel();
	    cp1.setLayout(new BoxLayout(cp1, BoxLayout.X_AXIS));
	    cp1.add(new JLabel("Instance:"));
	    cp1.add(SELECTION);
	    cp2 = new JPanel();
	    cp2.add(new JLabel("Integrator:"));
	    cp2.add(INTEGRATOR);
	    cp2.add(Box.createRigidArea(new Dimension(5,5)));
	    cp2.add(new JLabel("Steplength:"));
	    cp2.add(STEPLENGTH);

	    tp = new JPanel();
	    tp.setLayout(new BoxLayout(tp, BoxLayout.X_AXIS));
	    tp.add(Box.createRigidArea(new Dimension(5,5)));
	    tp.add(new JLabel("dt="));
	    tp.add(DT);
	    tp.add(Box.createRigidArea(new Dimension(5,5)));
	    tp.add(new JLabel("warp="));
	    tp.add(WARP);
	    tp.add(Box.createRigidArea(new Dimension(5,5)));
	    tp.add(new JLabel("n="));
	    tp.add(N);
	    tp.add(Box.createRigidArea(new Dimension(5,5)));
	    tp.add(new JLabel("center on="));
	    tp.add(J0);

	    bp = new JPanel();
	    bp.setLayout(new BoxLayout(bp, BoxLayout.X_AXIS));
	    bp.add(START);
	    bp.add(PAUSEPLAY);
	    bp.add(TRAIL);
	    bp.add(ZOOMIN);
	    bp.add(ZOOMOUT);
	    bp.add(SHOWORIG);

	    cc = new JanusCanvas();
	    // cc.addWindowListener(this);
	    cc.setSize(500,500);
	    cc.setVisible(true);

	    Container c = this;
	    c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
	    c.add(cc);
	    c.add(cp1);
	    c.add(cp2);
	    //c.add(Box.createRigidArea(new Dimension(50,50)));
	    c.add(tp);
	    c.add(bp);
	    // add(cc);
	    // cc.show();
	}

	public void start() {
		// No-op for this simulation
	}

	public void itemStateChanged(ItemEvent e) {
	  // Enable buttons when a valid instance is selected
	  if (!e.getItem().equals("--Select One--")) {
		START.setEnabled(true);
		PAUSEPLAY.setEnabled(true);
		TRAIL.setEnabled(true);
		ZOOMIN.setEnabled(true);
		ZOOMOUT.setEnabled(true);
		SHOWORIG.setEnabled(true);
	  }

	  if (e.getItem().equals("LagrangeN"))
	  	{dt=dt_fix=0.001; j0=0; warp=5; n=100; randwalk=0; N.enable();
	        STEPLENGTH.setSelectedItem("Fixed");
		} else 
	  if (e.getItem().equals("FigureEight3")) 
	  	{dt=dt_fix=0.001; j0=0; warp=5; n=3; randwalk=0; N.disable();
	        STEPLENGTH.setSelectedItem("Fixed");
		} else 
	  if (e.getItem().equals("Gaussian")) 
	  	{dt=dt_fix=0.001; j0=0; warp=5; n=100; randwalk=0; N.enable();
	        STEPLENGTH.setSelectedItem("Fixed");
		} else 
	  if (e.getItem().equals("Random")) 
	  	{dt=dt_fix=0.001; j0=0; warp=5; n=100; randwalk=0; N.enable();
	        STEPLENGTH.setSelectedItem("Fixed");
		} else 
	  if (e.getItem().equals("Janus and 5 others")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5000; n=7; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Janus and 19 others")) 
	  	{dt=dt_fix=0.00005; j0=2; warp=500; n=21; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Janus and 99 others")) 
	  	{dt=dt_fix=0.00005; j0=2; warp=50; n=101; randwalk=1; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Saturn's rings")) 
	  	{dt=dt_fix=0.00005; j0=0; warp=1; n=61; randwalk=1; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("ideal Epimetheus/Janus")) 
	  	{dt=dt_fix=0.00001; j0=1; warp=5000; n=3; randwalk=5; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Ruptured Epimetheus/Janus")) 
	  	{dt=dt_fix=0.00001; j0=1; warp=5000; n=3; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Epimetheus/Janus separated")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5000; n=3; randwalk=1; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("ephemeris Epimetheus/Janus")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5000; n=3; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Epimetheus/Janus at L4/L5")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5000; n=3; randwalk=1; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Sun/Saturn/Epimetheus/Janus")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5000; n=4; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Saturn/Janus")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5; n=192; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Saturn/Janus/L5")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5; n=192; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Dione/Helene")) 
	  	{dt=dt_fix=0.00001; j0=2; warp=5000; n=3; randwalk=1; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/2048;} else 
	  if (e.getItem().equals("Tethys/Telesto/Calypso")) 
	  	{dt=dt_fix=0.00001; j0=1; warp=5000; n=4; randwalk=1; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/2048;} else 
	  if (e.getItem().equals("Saturn's Inner Moons")) 
	  	{dt=dt_fix=0.00001; j0=1; warp=500; n=12; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/2048;} else 
	  if (e.getItem().equals("ephemeris Saturn's Moons")) 
	  	{dt=dt_fix=0.00001; j0=0; warp=5; n=18; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/512;} else 
	  if (e.getItem().equals("ephemeris Sun/Venus/Earth/Mars/2002AA29")) 
	  	{dt=dt_fix=0.0001; j0=1; warp=100; n=7; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4;} else 
	  if (e.getItem().equals("Solar System")) 
	  	{dt=dt_fix=1e-4; j0=0; warp=1000; n=11; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/1;} else 
	  if (e.getItem().equals("perfect Saturn/Janus")) 
	  	{dt=dt_fix=0.00001; j0=1; warp=5; n=2; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/4096;} else 
	  if (e.getItem().equals("Jupiter/Saturn resonance")) 
	  	{dt=dt_fix=0.1; j0=2; warp=5; n=3; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/0.5;} else 
	  if (e.getItem().equals("Binary Star with Planet"))
	  	{dt=dt_fix=0.001; j0=-1; warp=100; n=3; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/2;} else 
	  if (e.getItem().equals("Big Mimas")) 
	  	{dt=dt_fix=0.00001; j0=1; warp=500; n=4; randwalk=0; N.enable(); 
	        STEPLENGTH.setSelectedItem("Fixed");
		    zoom=10.0/2048;} else 
	  if (STEPLENGTH.getSelectedItem().equals("Fixed")) {
		steplength = FIXED;
		dt = dt_fix;
		DT.setText(""+dt_fix); } else
	  if (STEPLENGTH.getSelectedItem().equals("Variable")) {
		dt = dt_var;
		steplength = VARIABLE;
		DT.setText(""+dt_var); } else
	  {}
	  DT.setText(""+dt);
	  WARP.setText(""+warp); N.setText(""+n); J0.setText(""+j0);
	}

        public void actionPerformed(ActionEvent e)
        {
	    int j;
	    double mv;
	    double r=0, th=0, v=0;
	    // double v_escape=0;
	    double G;

	    // G=1.177e-4;
	    G=1.183804e-4;

	    n = SL.atoi(N.getText());
	    int n7 = (n<7)?7:n;

	    double m[];
	    double x[];
	    double y[];
	    double z[];
	    double vx[];
	    double vy[];
	    double vz[];
	    double rad[];
	    double J2[];
	    Color  col[];
	    String name[];
	    double startDate;
	    double pathx[][] = null;
	    double pathy[][] = null;
	    double pathz[][] = null;
	    double rad0[] = null;
	    double[][] as = null;
	    double[][] ac = null;
	    double[][] bs = null;
	    double[][] bc = null;
	    int i, k, M=0, N=0, K=0;

	    if (INTEGRATOR.getSelectedItem().equals("Euler")) {
		integrator = EULER;
	    } else
	    if (INTEGRATOR.getSelectedItem().equals("Midpoint (Leapfrog)")) {
		integrator = MIDPOINT;
	    } else
	    if (INTEGRATOR.getSelectedItem().equals("Hermite")) {
		integrator = HERMITE;
	    } else
	    if (INTEGRATOR.getSelectedItem().equals("Gas Model")) {
		integrator = GASMODEL;
	    } else
	    if (INTEGRATOR.getSelectedItem().equals("RungeKutta")) {
		integrator = RUNGEKUTTA;
	    } else
	    if (INTEGRATOR.getSelectedItem().equals("TrapNewt")) {
		integrator = TRAPNEWT;
	    } else
	    if (INTEGRATOR.getSelectedItem().equals("Animate Only")) {
		integrator = ANIMATE;
	    } 

	    /*
	    if (STEPLENGTH.getSelectedItem().equals("Fixed")) {
		steplength = FIXED;
		DT.setText(""+dt_fix); 
	    } else
	    if (STEPLENGTH.getSelectedItem().equals("Variable")) {
		steplength = VARIABLE;
		DT.setText(""+dt_var); 
	    } 
	    */

	    if (e.getSource() == START) {
		if (SELECTION.getSelectedItem().equals(
			    "--Select One--")) {
		  return;
		} else 
		pathx = null; pathy = null; pathz = null;
		Data3d.init(SELECTION.getSelectedItem().toString(), n, G);
		M=Data3d.M;
		N=Data3d.N;
		K=Data3d.K;
		m=Data3d.m;
		rad=Data3d.rad;
		J2=Data3d.J2;
		col=Data3d.col;
		name=Data3d.OrbName;
		startDate=Data3d.startDate;
		x=Data3d.x;
		y=Data3d.y;
		z=Data3d.z;
		vx=Data3d.vx;
		vy=Data3d.vy;
		vz=Data3d.vz;
		pathx = Data3d.pathx;
		pathy = Data3d.pathy;
		pathz = Data3d.pathz;
		rad0=Data3d.rad0;

		dt = SL.atof(DT.getText());
		j0 = SL.atoi(J0.getText());
		warp = SL.atoi(WARP.getText());

                if (randwalk == 3) {
		      th = 2*Math.PI*Math.random();
		      double phi = 2*Math.PI*Math.random();
		      double dv = 0.1*Math.sqrt(vx[1]*vx[1]+vy[1]*vy[1]);
		      System.out.print("th = "+th);
		      System.out.print(", phi = "+phi);
		      System.out.println(", dv = "+dv);

		      // vx[1] += dv*Math.cos(th)*Math.cos(phi);
		      // vy[1] += dv*Math.sin(th)*Math.cos(phi);
		      // vz[1] += dv*Math.sin(phi);

		      vx[1] += 0.0126;
		      // vy[1] += 0.00262;
		      // vz[1] += -0.3889;
		      vx[2] += -0.0120;
		      // vy[2] += 0.00041;
		      // vz[2] += -0.1038;
	        }

		M=0; for (j=0; j<n; j++) { M += m[j]; }
		mv=0; for (j=0; j<n; j++) { mv += m[j]*vx[j]; }
		      for (j=0; j<n; j++) { vx[j] -= mv/M; }
		mv=0; for (j=0; j<n; j++) { mv += m[j]*vy[j]; }
		      for (j=0; j<n; j++) { vy[j] -= mv/M; }
		mv=0; for (j=0; j<n; j++) { mv += m[j]*vz[j]; }
		      for (j=0; j<n; j++) { vz[j] -= mv/M; }

		System.out.print("x[1] = "+x[1]);
		System.out.print(", y[1] = "+y[1]);
		System.out.print(", z[1] = "+z[1]);
		System.out.print(", vx[1] = "+vx[1]);
		System.out.print(", vy[1] = "+vy[1]);
		System.out.print(", vz[1] = "+vz[1]);
		System.out.print(", x[2] = "+x[2]);
		System.out.print(", y[2] = "+y[2]);
		System.out.print(", z[2] = "+z[2]);
		System.out.print(", vx[2] = "+vx[2]);
		System.out.print(", vy[2] = "+vy[2]);
		System.out.print(", vz[2] = "+vz[2]);
		System.out.print("\n");
		cc.setParams( n,m,x,y,z,vx,vy,vz,rad,J2,col,name,startDate,
			      pathx,pathy,pathz,
			      G,rad0,dt,j0,warp,zoom,integrator,steplength,
			      showorig, randwalk);
		cc.timer.start();
		System.out.println("zoom = "+zoom);
	    } else if (e.getSource() == PAUSEPLAY) {
		if (PAUSEPLAY.getText().equals("Pause")) {
		    PAUSEPLAY.setText("Play");
		    PAUSEPLAY.setToolTipText("Restart the simulation");
		    cc.timer.stop();
		} else
		if (PAUSEPLAY.getText().equals("Play")) {
		    PAUSEPLAY.setText("Pause");
		    PAUSEPLAY.setToolTipText("Pause the simulation");
		    // cc.timer.setDelay(dt);
		    cc.timer.start();
		} 
	    } else if (e.getSource() == TRAIL) {
		if (TRAIL.getText().equals("Show Trails")) {
		    TRAIL.setText("Hide Trails");
		    TRAIL.setToolTipText("Show historical trails");
		    cc.setTrails(true);
		    if (menuTrailsItem != null) menuTrailsItem.setState(true);
		} else
		if (TRAIL.getText().equals("Hide Trails")) {
		    TRAIL.setText("Show Trails");
		    TRAIL.setToolTipText("Hide historical trails");
		    cc.setTrails(false);
		    if (menuTrailsItem != null) menuTrailsItem.setState(false);
		} 
	    } else if (e.getSource() == SHOWORIG) {
		if (SHOWORIG.getText().equals("Orig")) {
		    SHOWORIG.setText("Current");
		    SHOWORIG.setToolTipText("Show current position");
		    showorig = true;
		} else
		if (SHOWORIG.getText().equals("Current")) {
		    SHOWORIG.setText("Orig");
		    SHOWORIG.setToolTipText("Show original position");
		    showorig = false;
		} 
		cc.setAnimEffects(dt,j0,warp,zoom,showorig,
			integrator,steplength);
	    } else if (e.getSource() == ZOOMIN) {
		zoom /= 2;
		if (cc != null) {
		    cc.setAnimEffects(dt,j0,warp,zoom,showorig,
			    integrator,steplength);
		    cc.timer.start();
		}
	    } else if (e.getSource() == ZOOMOUT) {
		zoom *= 2;
		if (cc != null) {
		    cc.setAnimEffects(dt,j0,warp,zoom,showorig,
			    integrator,steplength);
		    cc.timer.start();
		}
	    } else if (e.getSource() == DT) {
		dt = SL.atof(DT.getText());
		System.out.println("dt = "+dt);
		if (steplength==FIXED) {dt_fix = dt;}
		                  else {dt_var = dt;}
		if (cc != null) {
		    cc.setAnimEffects(dt,j0,warp,zoom,showorig,
			    integrator,steplength);
		    cc.timer.start();
		}
	    } else if (e.getSource() == J0) {
		j0 = SL.atoi(J0.getText());
		if (cc != null) {
		    cc.setAnimEffects(dt,j0,warp,zoom,showorig,
			    integrator,steplength);
		    cc.timer.start();
		}
	    } else if (e.getSource() == WARP) {
		warp = SL.atoi(WARP.getText());
		if (cc != null) {
		    cc.setAnimEffects(dt,j0,warp,zoom,showorig,
			    integrator,steplength);
		    cc.timer.start();
		}
	    }
	    cc.setAnimEffects(dt,j0,warp,zoom,showorig, integrator,steplength);
        }

	public void stop()
	{
	    if (cc != null) if (cc.timer != null) cc.timer.stop();
	}

	public void windowClosing(WindowEvent e)
	{
	    cc.timer.stop();
	    cc.setVisible(false);
	}
	public void windowClosed(WindowEvent e) { }
	public void windowOpened(WindowEvent e) { }
	public void windowIconified(WindowEvent e) { cc.timer.stop(); }
	public void windowDeiconified(WindowEvent e) { cc.timer.start(); }
	public void windowActivated(WindowEvent e) { }
	public void windowDeactivated(WindowEvent e) { }

	public void setupMenuBar(Frame frame) {
		MenuBar menuBar = new MenuBar();

		// Controls menu
		Menu controlsMenu = new Menu("Controls");
		MenuItem startItem = new MenuItem("Start", new MenuShortcut(KeyEvent.VK_R));
		MenuItem pauseItem = new MenuItem("Pause", new MenuShortcut(KeyEvent.VK_P));
		startItem.addActionListener(e -> START.doClick());
		pauseItem.addActionListener(e -> PAUSEPLAY.doClick());
		controlsMenu.add(startItem);
		controlsMenu.add(pauseItem);

		// View menu
		Menu viewMenu = new Menu("View");
		menuTrailsItem = new CheckboxMenuItem("Show Trails", false);
		menuTrailsItem.setShortcut(new MenuShortcut(KeyEvent.VK_T));
		menuTrailsItem.addItemListener(e -> {
			if (menuTrailsItem.getState()) {
				if (TRAIL.getText().equals("Show Trails")) {
					TRAIL.doClick();
				}
			} else {
				if (TRAIL.getText().equals("Hide Trails")) {
					TRAIL.doClick();
				}
			}
		});
		viewMenu.add(menuTrailsItem);
		viewMenu.addSeparator();
		MenuItem zoomInItem = new MenuItem("Zoom In", new MenuShortcut(KeyEvent.VK_EQUALS));
		MenuItem zoomOutItem = new MenuItem("Zoom Out", new MenuShortcut(KeyEvent.VK_MINUS));
		zoomInItem.addActionListener(e -> ZOOMIN.doClick());
		zoomOutItem.addActionListener(e -> ZOOMOUT.doClick());
		viewMenu.add(zoomInItem);
		viewMenu.add(zoomOutItem);

		// Help menu
		Menu helpMenu = new Menu("Help");
		MenuItem homePageItem = new MenuItem("Prof. Vanderbei's Home Page");
		homePageItem.addActionListener(e -> {
			try {
				Desktop.getDesktop().browse(new URI("https://vanderbei.princeton.edu"));
			} catch (Exception ex) {
				ex.printStackTrace();
			}
		});
		helpMenu.add(homePageItem);

		menuBar.add(controlsMenu);
		menuBar.add(viewMenu);
		menuBar.add(helpMenu);

		frame.setMenuBar(menuBar);
	}
}
