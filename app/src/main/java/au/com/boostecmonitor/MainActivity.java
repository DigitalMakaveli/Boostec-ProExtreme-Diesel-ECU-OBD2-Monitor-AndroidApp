package au.com.boostecmonitor;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
  static class Sensor {
    final int pid; final String label, unit; final int bytes;
    Sensor(int p,String l,String u,int b){pid=p;label=l;unit=u;bytes=b;}
    double value(int[] x){int a=x[0],b=x.length>1?x[1]:0;
      switch(pid){
        case 0x04:return a*100.0/255; case 0x05:case 0x0F:case 0x46:return a-40;
        case 0x0B:return a; case 0x0C:return (256*a+b)/4.0; case 0x0D:return a;
        case 0x10:return (256*a+b)/100.0; case 0x11:case 0x2F:case 0x45:return a*100.0/255;
        case 0x0E:return a/2.0-64; case 0x1F:return 256*a+b;
        case 0x22:return (256*a+b)*0.079; case 0x23:return (256*a+b)*10;
        case 0x33:return a; case 0x42:return (256*a+b)/1000.0;
        case 0x43:return (256*a+b)*100.0/255; case 0x44:return (256*a+b)/32768.0;
        case 0x5C:return a-40; case 0x5E:return (256*a+b)/20.0;
        default:return a;
      }
    }
  }
  static final Sensor[] KNOWN={
    new Sensor(0x04,"Calculated load","%",1),new Sensor(0x05,"Coolant temperature","°C",1),
    new Sensor(0x0B,"Manifold pressure","kPa",1),new Sensor(0x0C,"Engine speed","rpm",2),
    new Sensor(0x0D,"Vehicle speed","km/h",1),new Sensor(0x0E,"Timing advance","°",1),
    new Sensor(0x0F,"Intake air temperature","°C",1),new Sensor(0x10,"Mass air flow","g/s",2),
    new Sensor(0x11,"Throttle position","%",1),new Sensor(0x1F,"Run time","s",2),
    new Sensor(0x22,"Fuel rail pressure (relative)","kPa",2),new Sensor(0x23,"Fuel rail pressure","kPa",2),
    new Sensor(0x2F,"Fuel level","%",1),new Sensor(0x33,"Barometric pressure","kPa",1),
    new Sensor(0x42,"Control module voltage","V",2),new Sensor(0x43,"Absolute load","%",2),
    new Sensor(0x44,"Commanded air-fuel equivalence ratio","λ",2),new Sensor(0x45,"Relative throttle","%",1),
    new Sensor(0x46,"Ambient temperature","°C",1),new Sensor(0x5C,"Engine oil temperature","°C",1),
    new Sensor(0x5E,"Engine fuel rate","L/h",2)
  };
  final Handler ui=new Handler(Looper.getMainLooper()); final ExecutorService worker=Executors.newSingleThreadExecutor();
  BluetoothSocket socket; InputStream input; OutputStream output; volatile boolean connected=false, polling=false;
  final LinkedHashMap<Integer,Sensor> available=new LinkedHashMap<>(); final Map<Integer,Double> values=new HashMap<>();
  final Set<Integer> selected=new HashSet<>(); LinearLayout content; TextView status; String state="Disconnected";
  int bg=Color.rgb(12,20,31), card=Color.rgb(26,40,56), fg=Color.WHITE, accent=Color.rgb(84,214,184);
  @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
    String saved=getPreferences(0).getString("selected","0C,05,0B,0F,42");for(String p:saved.split(","))try{selected.add(Integer.parseInt(p,16));}catch(Exception ignored){}
    showDashboard();}
  TextView text(String s,int size,int colour){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(colour);t.setPadding(10,12,10,12);return t;}
  GradientDrawable shape(int c){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(22);return d;}
  Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->r.run());return b;}
  void shell(String title){ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(bg);content=new LinearLayout(this);content.setPadding(18,14,18,28);content.setOrientation(1);sc.addView(content);setContentView(sc);
    TextView h=text(title,27,fg);h.setTypeface(null,Typeface.BOLD);content.addView(h);status=text(state,14,accent);content.addView(status);
    LinearLayout nav=new LinearLayout(this);nav.addView(button("Dashboard",()->showDashboard()),new LinearLayout.LayoutParams(0,-2,1));nav.addView(button("Sensors",()->showSensors()),new LinearLayout.LayoutParams(0,-2,1));nav.addView(button("Connect",()->showConnect()),new LinearLayout.LayoutParams(0,-2,1));content.addView(nav);}
  void showDashboard(){dashboard=true;shell("BOOSTEC MONITOR"); if(!connected)content.addView(text("Not connected. Pair the ELM327 in Android Bluetooth settings, then select Connect.",16,fg));
    int count=0;for(Sensor s:KNOWN){if(!selected.contains(s.pid))continue;count++;LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setPadding(22,12,22,12);tile.setBackground(shape(card));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,7,0,7);content.addView(tile,lp);
      tile.addView(text(s.label,16,accent));Double v=values.get(s.pid);TextView number=text(v==null?"-- "+s.unit:String.format(Locale.US,"%.1f %s",v,s.unit),29,fg);number.setTypeface(null,Typeface.BOLD);tile.addView(number);}
    if(count==0)content.addView(text("No sensors selected. Open Sensors to choose readouts.",17,fg));
    content.addView(text("Read-only monitoring • Values depend on ECU support • Not a safety-critical gauge",12,Color.LTGRAY));}
  void showSensors(){dashboard=false;shell("SELECT SENSORS");content.addView(text("Tick parameters to show on the dashboard. Only advertised and decoded standard OBD2 parameters are listed after a successful scan.",15,fg));
    if(available.isEmpty())content.addView(text("No scan results yet. Connect to your adapter and scan the ECU.",16,accent));
    for(Sensor s:available.values()){CheckBox cb=new CheckBox(this);cb.setText(s.label+" (01"+String.format(Locale.US,"%02X",s.pid)+")");cb.setTextColor(fg);cb.setTextSize(16);cb.setPadding(10,8,8,8);cb.setChecked(selected.contains(s.pid));cb.setOnCheckedChangeListener((v,on)->{if(on)selected.add(s.pid);else selected.remove(s.pid);save();});content.addView(cb);}}
  void save(){StringBuilder b=new StringBuilder();for(int p:selected){if(b.length()>0)b.append(',');b.append(String.format(Locale.US,"%02X",p));}getPreferences(0).edit().putString("selected",b.toString()).apply();}
  void showConnect(){dashboard=false;shell("CONNECT TO ECU");content.addView(text("Pair your Bluetooth Classic ELM327 in Android settings first. Then choose it below.",16,fg));
    content.addView(button("Refresh paired devices",()->showConnect()));
    if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){content.addView(button("Allow nearby devices",()->requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},12)));return;}
    BluetoothManager bm=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);BluetoothAdapter adapter=bm==null?null:bm.getAdapter();if(adapter==null){content.addView(text("Bluetooth unavailable",16,fg));return;}
    if(!adapter.isEnabled()){content.addView(text("Enable Bluetooth in Android settings.",16,fg));return;}
    try{for(BluetoothDevice d:adapter.getBondedDevices()){String name=d.getName();content.addView(button((name==null?"Bluetooth device":name)+"  "+d.getAddress(),()->connect(d)));}}catch(SecurityException e){setState("Bluetooth permission required");}
    if(connected)content.addView(button("Disconnect",()->disconnect()));}
  void setState(String s){state=s;ui.post(()->{if(status!=null)status.setText(s);});}
  void connect(BluetoothDevice device){polling=false;close();setState("Connecting...");worker.execute(()->{try{
    BluetoothManager bm=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);bm.getAdapter().cancelDiscovery();
    BluetoothSocket sock=device.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));sock.connect();socket=sock;input=sock.getInputStream();output=sock.getOutputStream();
    for(String cmd:new String[]{"ATZ","ATE0","ATL0","ATS0","ATH0","ATSP0"}){String r=command(cmd);if(r.contains("?")&& !cmd.equals("ATZ"))throw new IOException("Adapter rejected "+cmd);}
    connected=true;setState("Connected. Scanning standard OBD2 sensors...");scan();if(available.isEmpty())setState("Connected, but no supported decoded PIDs found");else setState("Connected • "+available.size()+" sensors available");polling=true;ui.post(()->showSensors());poll();
  }catch(Exception e){setState("Connection/scan failed: "+e.getMessage());close();ui.post(()->showConnect());}});}
  synchronized String command(String cmd)throws IOException{if(output==null||input==null)throw new IOException("Not connected");while(input.available()>0)input.read();output.write((cmd+"\r").getBytes(StandardCharsets.US_ASCII));output.flush();StringBuilder b=new StringBuilder();long until=System.currentTimeMillis()+4500;while(System.currentTimeMillis()<until){if(input.available()>0){int c=input.read();if(c=='>' )return b.toString();if(c>=0)b.append((char)c);}else try{Thread.sleep(15);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}}throw new IOException("Timeout on "+cmd);}
  // Extract mode 01 response, accepting headers, spaces and line breaks; reject non-hex status text.
  int[] response(String raw,int pid){String[] lines=raw.toUpperCase(Locale.US).split("[\r\n]+");for(String line:lines){String cleaned=line.replaceAll("[^0-9A-F]","");String marker=String.format(Locale.US,"41%02X",pid);int at=cleaned.indexOf(marker);if(at<0)continue;String data=cleaned.substring(at+4);if(data.length()<2)continue;int[] out=new int[data.length()/2];try{for(int i=0;i<out.length;i++)out[i]=Integer.parseInt(data.substring(i*2,i*2+2),16);return out;}catch(Exception ignored){}}return null;}
  void scan()throws IOException{available.clear();Set<Integer> advertised=new HashSet<>();for(int base=0;base<=0xE0;base+=0x20){int[] bytes=response(command(String.format(Locale.US,"01%02X",base)),base);if(bytes==null||bytes.length<4){if(base==0)throw new IOException("ECU did not answer standard PID 0100");break;}for(int i=0;i<32;i++)if((bytes[i/8]&(0x80>>(i%8)))!=0)advertised.add(base+i+1);if(!advertised.contains(base+0x20))break;}
    for(Sensor s:KNOWN)if(advertised.contains(s.pid))available.put(s.pid,s);}
  void poll(){int refresh=0;while(polling&&connected){try{List<Sensor> current=new ArrayList<>();for(Sensor s:available.values())if(selected.contains(s.pid))current.add(s);if(current.isEmpty()){Thread.sleep(500);continue;}
      for(Sensor s:current){if(!polling)break;try{int[] data=response(command(String.format(Locale.US,"01%02X",s.pid)),s.pid);if(data!=null&&data.length>=s.bytes){values.put(s.pid,s.value(data));}}catch(IOException ex){setState("Read error: "+ex.getMessage());polling=false;break;}}
      if(++refresh%1==0)ui.post(()->{if(content!=null && status!=null && state.startsWith("Connected") && currentScreenDashboard())showDashboard();});
    }catch(Exception e){setState("Polling stopped: "+e.getMessage());break;}}close();}
  boolean dashboard=false; boolean currentScreenDashboard(){return dashboard;}
  void disconnect(){polling=false;connected=false;close();setState("Disconnected");showConnect();}
  void close(){connected=false;try{if(socket!=null)socket.close();}catch(Exception ignored){}socket=null;input=null;output=null;}
  @Override protected void onDestroy(){polling=false;close();worker.shutdownNow();super.onDestroy();}
  @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);showConnect();}
}
