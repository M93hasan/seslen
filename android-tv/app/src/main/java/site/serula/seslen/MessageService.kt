package site.serula.seslen
import android.app.*
import android.os.*
import android.content.*
import android.graphics.Color
import android.media.*
import android.speech.tts.*
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.*
import java.util.Locale
import java.net.*
import java.util.concurrent.Executors

class MessageService:Service(),TextToSpeech.OnInitListener {
 private val h=Handler(Looper.getMainLooper())
 private val io=Executors.newSingleThreadExecutor()
 private val p by lazy{getSharedPreferences("seslen",0)}
 private lateinit var tts:TextToSpeech
 private var ready=false
 private var view:View?=null
 private var current:JSONObject?=null
 private var player:MediaPlayer?=null
 private var cycle=RepeatCycle()
 private var lifetime=DisplayLifetime()
 private val polling=java.util.concurrent.atomic.AtomicBoolean(false)
 private var generation=0
 private var stopped=false
 private val power by lazy{getSystemService(PowerManager::class.java)}
 private var lastWakeAttempt=-60000L
 @Suppress("DEPRECATION")
 private fun tryWake(){
  val now=SystemClock.elapsedRealtime()
  if(now-lastWakeAttempt<30000L)return
  lastWakeAttempt=now
  try{
   val lock=power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,"Seslen:IncomingMessage")
   lock.setReferenceCounted(false)
   lock.acquire(10000L)
  }catch(e:Exception){p.edit().putString("receiverStatus","Ekran uyandırılamadı · Mesaj bekliyor").apply()}
 }
 private fun screenReady():Boolean{
  if(power.isInteractive)return true
  if(p.getBoolean("wakeOnMessage",true))tryWake()
  p.edit().putString("receiverStatus","Ekran uyuyor · Mesaj bekliyor").apply()
  return false
 }
 private var focus:AudioFocusRequest?=null
 private val audio by lazy{getSystemService(AudioManager::class.java)}
 private val wm by lazy{getSystemService(WindowManager::class.java)}
 override fun onBind(i:Intent?)=null
 override fun onCreate(){super.onCreate()
 val nm=getSystemService(NotificationManager::class.java);nm.createNotificationChannel(NotificationChannel("receiver","Seslen alıcısı",NotificationManager.IMPORTANCE_LOW))
 val pi=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
 startForeground(1,Notification.Builder(this,"receiver").setSmallIcon(R.drawable.seslen_logo).setContentTitle("Seslen mesaj bekliyor").setContentText("Alıcı etkin • ayarlar için açın").setContentIntent(pi).build())
 tts=TextToSpeech(this,this);h.post(poll);h.postDelayed(checkForUpdates,60000L)
 }
 override fun onInit(status:Int){ready=status==TextToSpeech.SUCCESS&&tts.setLanguage(Locale.forLanguageTag("tr-TR"))>=0
 tts.setOnUtteranceProgressListener(object:UtteranceProgressListener(){override fun onStart(id:String?){};override fun onDone(id:String?){h.post{if(id==generation.toString())again()}};@Deprecated("API") override fun onError(id:String?){h.post{if(id==generation.toString())fail()}}})
 next()
 }
 override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int {if(i?.getBooleanExtra("test",false)==true){enqueue(JSONObject().put("id","test-"+System.currentTimeMillis()).put("text","Seslen hazır. Türkçe sesli mesaj testi. Ğ, ş, ı, ö, ü, ç."));next()};return START_STICKY}
 private fun read(key:String)=JSONArray(p.getString(key,"[]"))
 private fun write(key:String,a:JSONArray){p.edit().putString(key,a.toString()).commit()}
 @Synchronized private fun enqueue(m:JSONObject){val a=read("inbox");val done=read("outbox");if((0 until a.length()).any{a.getJSONObject(it).getString("id")==m.getString("id")}||(0 until done.length()).any{done.getJSONObject(it).getString("id")==m.getString("id")})return;a.put(m);write("inbox",a)}
 // Passive update discovery only. Never installs or changes user settings in the background.
 private val checkForUpdates=object:Runnable{override fun run(){
  if(stopped)return
  io.execute{
   try{
    val release=UpdateClient.findUpdate(this@MessageService)
    if(release!=null)UpdateClient.notifyAvailable(this@MessageService,release)
   }catch(_:Exception){/* Offline is normal; try again later. */}
  }
  h.postDelayed(this,6L*60L*60L*1000L)
 }}
 private val poll=object:Runnable{override fun run(){if(stopped)return
 val base=p.getString("base","")!!;val token=Vault(this@MessageService).token()
 if(token.isNotEmpty()&&base.isNotEmpty()&&polling.compareAndSet(false,true))io.execute{try{
 val out= synchronized(this@MessageService){read("outbox")}
 for(j in 0 until out.length()){val event=out.getJSONObject(j);Api.call(base,"/api/events",token,event);synchronized(this@MessageService){val a=read("outbox");val b=JSONArray();for(k in 0 until a.length())if(a.getJSONObject(k).getString("id")!=event.getString("id"))b.put(a.getJSONObject(k));write("outbox",b)}}
 val a=Api.call(base,"/api/inbox",token).getJSONArray("messages")
 p.edit().putString("receiverStatus",if(Settings.canDrawOverlays(this@MessageService))"Alıcı çevrimiçi · ${a.length()} bekleyen mesaj" else "Alıcı çevrimiçi · Ekranda gösterme izni gerekli").apply()
 h.post{for(j in 0 until a.length())enqueue(a.getJSONObject(j));next()}
 }catch(e:Exception){p.edit().putString("receiverStatus","Bağlantı hatası · "+(e.message?:"Sunucuya ulaşılamadı").take(120)).apply()}finally{polling.set(false)}}
 h.postDelayed(this,5000)
 }}
 private fun next(){if(stopped)return;if(current!=null||view!=null)return;val a=read("inbox");if(a.length()==0)return
 if(!Settings.canDrawOverlays(this)){p.edit().putString("receiverStatus","Mesaj bekliyor · Ekranda gösterme izni gerekli").apply();return}
 if(!screenReady())return
 lifetime=DisplayLifetime();current=a.getJSONObject(0);cycle=RepeatCycle(p.getInt("repeat",3).coerceIn(1,10));generation++
 val density=resources.displayMetrics.density
 fun dp(n:Int)=(n*density).toInt()
 fun rounded(color:Int,radius:Int,stroke:Int=0)=android.graphics.drawable.GradientDrawable().apply{setColor(color);cornerRadius=dp(radius).toFloat();if(stroke!=0)setStroke(dp(1),stroke)}
 val voice=current!!.optString("audio").isNotEmpty()
 val primary=Color.rgb(242,247,255)
 val secondary=Color.rgb(166,191,222)
 val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(28),dp(22),dp(28),dp(18));background=rounded(Color.rgb(22,36,58),22,Color.rgb(56,87,125));isFocusableInTouchMode=true}
 val header=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
 header.addView(ImageView(this).apply{setImageResource(R.drawable.seslen_logo);scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription="Seslen logosu"},LinearLayout.LayoutParams(dp(56),dp(56)).apply{rightMargin=dp(14)})
 val titles=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
 titles.addView(TextView(this).apply{text="Seslen";textSize=23f;setTypeface(null,android.graphics.Typeface.BOLD);setTextColor(primary)})
 titles.addView(TextView(this).apply{text="Sana yeni bir mesaj var";textSize=15f;setTextColor(secondary)})
 header.addView(titles,LinearLayout.LayoutParams(0,-2,1f))
 header.addView(TextView(this).apply{text=if(voice)"Sesli mesaj" else "Yazılı mesaj";textSize=14f;setTextColor(Color.rgb(184,217,255));setPadding(dp(12),dp(7),dp(12),dp(7));background=rounded(Color.rgb(35,63,97),16)})
 box.addView(header)
 val scroll=ScrollView(this).apply{isFillViewport=true;isFocusable=true;clipToPadding=false}
 val content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(6),dp(14),dp(6),dp(14))}
 if(voice)content.addView(TextView(this).apply{text="▂ ▅ ▇ ▃ ▆ ▂";textSize=27f;gravity=Gravity.CENTER;setTextColor(Color.rgb(125,190,255))})
 content.addView(TextView(this).apply{text=current!!.optString("text").ifBlank{if(voice)"Sesli mesaj gönderildi" else "Yeni mesaj"};textSize=p.getInt("size",42).coerceIn(24,80).toFloat();setTextColor(primary);gravity=Gravity.CENTER;setLineSpacing(dp(5).toFloat(),1.05f);setTypeface(null,android.graphics.Typeface.NORMAL)})
 scroll.addView(content,FrameLayout.LayoutParams(-1,-2))
 box.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
 box.addView(View(this).apply{setBackgroundColor(Color.rgb(49,68,94))},LinearLayout.LayoutParams(-1,dp(1)))
 val ok=Button(this).apply{text="OK  ·  Görüldü olarak işaretle";isAllCaps=false;textSize=17f;setTextColor(Color.WHITE);minHeight=dp(48);backgroundTintList=android.content.res.ColorStateList.valueOf(Color.rgb(52,123,205));setOnClickListener{finish("seen")}}
 box.addView(ok,LinearLayout.LayoutParams(-2,-2).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=dp(10)})
 val progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=1000;progress=1000;progressTintList=android.content.res.ColorStateList.valueOf(Color.rgb(85,157,255));progressBackgroundTintList=android.content.res.ColorStateList.valueOf(Color.rgb(45,67,95))}
 box.addView(progress,LinearLayout.LayoutParams(-1,dp(4)).apply{topMargin=dp(8)})
 box.setOnKeyListener{_,key,event->if((key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER)&&event.action==KeyEvent.ACTION_UP){finish("seen");true}else false}
 val full=p.getBoolean("full",false);val width=if(full)-1 else (resources.displayMetrics.widthPixels*0.85).toInt();val height=if(full)-1 else (resources.displayMetrics.heightPixels*0.80).toInt()
 try{wm.addView(box,WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_DIM_BEHIND or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,android.graphics.PixelFormat.TRANSLUCENT).apply{gravity=Gravity.CENTER;dimAmount=.45f});view=box;ok.requestFocus();box.alpha=0f;box.scaleX=.98f;box.scaleY=.98f;box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()}catch(e:Exception){p.edit().putString("receiverStatus","Mesaj görüntülenemedi · Ekran iznini kontrol et").apply();current=null;return}
 val progressGeneration=generation
 val started=SystemClock.elapsedRealtime()
 val duration=p.getInt("duration",60).coerceAtLeast(1)*1000L
 h.post(object:Runnable{override fun run(){if(progressGeneration!=generation||view!==box)return;val remaining=(duration-(SystemClock.elapsedRealtime()-started)).coerceAtLeast(0L);progress.progress=(1000L*remaining/duration).toInt();if(remaining>0)h.postDelayed(this,250)}})
 val mid=current!!.getString("id");if(!mid.startsWith("test-"))io.execute{try{Api.call(p.getString("base","")!!,"/api/events",Vault(this).token(),JSONObject().put("id",mid).put("status","delivered"))}catch(e:Exception){}}
 val focusGeneration=generation
 focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setOnAudioFocusChangeListener{change->if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)h.post{if(focusGeneration==generation)fail()}}.build()
 if(audio.requestAudioFocus(focus!!)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){fail();return}
 val g=generation;h.postDelayed({if(g==generation&&lifetime.minimumElapsed())finish("finished")},p.getInt("duration",60)*1000L)
 h.postDelayed({if(g==generation)fail()},30*60*1000L)
 speak(g)
 }
 private fun speak(g:Int){if(stopped)return;if(g!=generation||current==null)return
 val m=current!!;val media=m.optString("audio")
 if(media.isNotEmpty()){
 io.execute{try{val base=p.getString("base","")!!;val c=URL(base+"/api/audio/"+UriEncode(media)).openConnection() as HttpURLConnection;c.connectTimeout=10000;c.readTimeout=15000;c.instanceFollowRedirects=false;c.setRequestProperty("Authorization","Bearer "+Vault(this).token())
 val file=java.io.File(cacheDir,"voice-$g");try{require(c.responseCode==200);c.inputStream.use{input->file.outputStream().use{out->val buf=ByteArray(8192);var total=0;while(true){val n=input.read(buf);if(n<0)break;total+=n;require(total<=5*1024*1024);out.write(buf,0,n)}}}}finally{c.disconnect()}
 h.post{if(g!=generation){file.delete();return@post};try{player=MediaPlayer().apply{setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build());setDataSource(file.absolutePath);val vol=p.getInt("volume",100)/100f;setVolume(vol,vol);setOnCompletionListener{file.delete();if(g==generation)again()};setOnErrorListener{_,_,_->file.delete();if(g==generation)fail();true};prepare();start()}}catch(e:Exception){file.delete();fail()}}
 }catch(e:Exception){h.post{if(g==generation)fail()}}}
 }else if(ready){tts.setSpeechRate(p.getInt("rate",100)/100f);if(tts.speak(m.optString("text"),TextToSpeech.QUEUE_FLUSH,Bundle().apply{putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,p.getInt("volume",100)/100f)},g.toString())==TextToSpeech.ERROR)fail()}else {h.postDelayed({if(g==generation){if(ready)speak(g)else fail()}},2500)}
 }
 private fun UriEncode(s:String)=java.net.URLEncoder.encode(s,"UTF-8")
 private fun again(){player?.release();player=null;if(cycle.playbackCompleted()){val g=generation;h.postDelayed({speak(g)},p.getInt("gap",3)*1000L)}else if(lifetime.playbackFinished())finish("finished")}
 private fun fail(){finish("failed")}
 @Synchronized private fun finish(status:String){val m=current?:return;cycle.acknowledge();generation++;tts.stop();player?.release();player=null;focus?.let{audio.abandonAudioFocusRequest(it)};focus=null;view?.let{wm.removeView(it)};view=null;current=null
 val id=m.getString("id");val out=read("outbox");if(!id.startsWith("test-"))out.put(JSONObject().put("id",id).put("status",status))
 val a=read("inbox");val b=JSONArray();for(i in 0 until a.length())if(a.getJSONObject(i).getString("id")!=id)b.put(a.getJSONObject(i))
 p.edit().putString("inbox",b.toString()).putString("outbox",out.toString()).commit();h.postDelayed({next()},500)
 }
 override fun onDestroy(){stopped=true;h.removeCallbacksAndMessages(null);generation++;tts.stop();tts.shutdown();player?.release();focus?.let{audio.abandonAudioFocusRequest(it)};view?.let{wm.removeView(it)};io.shutdownNow();super.onDestroy()}
}

