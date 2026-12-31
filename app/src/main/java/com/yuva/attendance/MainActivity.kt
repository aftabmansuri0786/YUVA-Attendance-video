package com.yuva.attendance

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

private data class Employee(val id:String,val name:String,val role:String="Employee")
private data class Entry(val employeeId:String,val name:String,val date:String,val checkIn:String,val late:Boolean)
private val staff = mutableStateListOf<Employee>()
private val logs = mutableStateListOf<Entry>()
private const val PREFS = "yuva_attendance_store"
private fun loadStore(context: Context) {
    val p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    if(staff.isEmpty()) {
        val a=runCatching { JSONArray(p.getString("employees",null) ?: "") }.getOrNull()
        if(a!=null) for(i in 0 until a.length()) { val o=a.optJSONObject(i) ?: continue; staff.add(Employee(o.optString("id"),o.optString("name"),o.optString("role","Office"))) }
        if(staff.isEmpty()) staff.addAll(listOf(Employee("EMP-014","Rahul Sharma","Office"),Employee("EMP-021","Priya Verma","Office"),Employee("EMP-032","Aman Khan","Office")))
    }
    if(logs.isEmpty()) {
        val a=runCatching { JSONArray(p.getString("logs",null) ?: "") }.getOrNull()
        if(a!=null) for(i in 0 until a.length()) { val o=a.optJSONObject(i) ?: continue; logs.add(Entry(o.optString("employeeId"),o.optString("name"),o.optString("date"),o.optString("checkIn"),o.optBoolean("late"))) }
    }
    saveStore(context)
}
private fun saveStore(context: Context) {
    val people=JSONArray(); staff.forEach { people.put(JSONObject().put("id",it.id).put("name",it.name).put("role",it.role)) }
    val records=JSONArray(); logs.forEach { records.put(JSONObject().put("employeeId",it.employeeId).put("name",it.name).put("date",it.date).put("checkIn",it.checkIn).put("late",it.late)) }
    context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString("employees",people.toString()).putString("logs",records.toString()).apply()
}
private fun now(pattern:String)=SimpleDateFormat(pattern,Locale.getDefault()).format(Date())
private fun mark(id:String, context: Context):String {
    val emp=staff.firstOrNull{it.id==id} ?: return "Employee ID not found"
    if(logs.any{it.employeeId==id && it.date==now("yyyy-MM-dd")}) return "Attendance already recorded today"
    val time=now("HH:mm")
    val late=time > "09:30"
    logs.add(0,Entry(id,emp.name,now("dd MMM yyyy"),time,late))
    saveStore(context)
    return "Attendance recorded for ${emp.name}"
}

class MainActivity:ComponentActivity(){ override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState); loadStore(this); setContent { YuvaApp() } } }

@Composable private fun YuvaApp(){
    var tab by remember { mutableStateOf("Home") }
    var notice by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf("Office") }
    val context= LocalContext.current
    val bg=Brush.verticalGradient(listOf(Color(0xFFF5F2FF),Color(0xFFEAF4FF),Color(0xFFFFF7F0)))
    MaterialTheme(colorScheme=lightColorScheme(primary=Color(0xFF6554D9),secondary=Color(0xFF8B7CF6),background=Color(0xFFF5F4FA))) {
        Box(Modifier.fillMaxSize().background(bg)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=18.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF6554D9)),contentAlignment=Alignment.Center){Icon(Icons.Default.QrCode2,null,tint=Color.White)}
                    Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)){Text("YUVA",fontSize=23.sp,fontWeight=FontWeight.Bold,color=Color(0xFF211B3B));Text("SMART ATTENDANCE",fontSize=10.sp,letterSpacing=1.7.sp,color=Color(0xFF77718C))}
                    IconButton(onClick={notice="YUVA is running in offline mode on this device."}){Icon(Icons.Default.NotificationsNone,null,tint=Color(0xFF38304F))}
                }
                when(tab){
                    "Home" -> HomeScreen(onScan={tab="Scan"},onAdd={showAdd=true},onPeople={tab="Employees"},onReports={tab="Reports"})
                    "Employees" -> EmployeesScreen(onAdd={showAdd=true},onQr={id->tab="QR:$id"})
                    "Scan" -> ScanScreen(onResult={notice=mark(it,context);tab="Home"})
                    "Reports" -> ReportsScreen()
                    else -> { val id=tab.removePrefix("QR:"); QrScreen(id) }
                }
                Spacer(Modifier.weight(1f))
                NavigationBar(containerColor=Color.White.copy(alpha=.72f),modifier=Modifier.padding(bottom=7.dp).clip(RoundedCornerShape(22.dp))) {
                    listOf("Home" to Icons.Default.Home,"Employees" to Icons.Default.Groups,"Scan" to Icons.Default.QrCodeScanner,"Reports" to Icons.Default.BarChart).forEach { (label,icon)-> NavigationBarItem(selected=tab==label,onClick={tab=label},icon={Icon(icon,null)},label={Text(label,fontSize=10.sp)}) }
                }
            }
            if(showAdd) AlertDialog(onDismissRequest={showAdd=false},title={Text("Add employee")},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){OutlinedTextField(newName,{newName=it},label={Text("Employee name")});OutlinedTextField(newRole,{newRole=it},label={Text("Department / site")})}},confirmButton={TextButton(onClick={if(newName.isNotBlank()){val id="EMP-${(100..999).random()}";staff.add(Employee(id,newName.trim(),newRole.trim()));saveStore(context);newName="";showAdd=false}}){Text("Create QR profile")}},dismissButton={TextButton(onClick={showAdd=false}){Text("Cancel")}})
            if(notice.isNotBlank()) AlertDialog(onDismissRequest={notice=""},confirmButton={TextButton(onClick={notice=""}){Text("OK")}},text={Text(notice)})
        }
    }
}

@Composable private fun GlassCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){Column(modifier.clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha=.78f)).border(1.dp,Color.White.copy(alpha=.95f),RoundedCornerShape(24.dp)).padding(16.dp),content=content)}
@Composable private fun HomeScreen(onScan:()->Unit,onAdd:()->Unit,onPeople:()->Unit,onReports:()->Unit){
    val present=logs.count{it.date==now("dd MMM yyyy")}
    Text("Good ${if(now("HH").toInt()<12) "morning" else "afternoon"}, Admin",fontSize=14.sp,color=Color(0xFF77718C));Text("Attendance overview",fontSize=25.sp,fontWeight=FontWeight.Bold,color=Color(0xFF211B3B));Text(now("EEEE, dd MMMM yyyy"),color=Color(0xFF77718C),fontSize=12.sp)
    Spacer(Modifier.height(17.dp))
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { Metric("Employees",staff.size.toString(),Icons.Default.Groups,Modifier.weight(1f));Metric("Present today",present.toString(),Icons.Default.CheckCircle,Modifier.weight(1f)) }
    Spacer(Modifier.height(12.dp));GlassCard(Modifier.fillMaxWidth()){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Quick attendance",fontWeight=FontWeight.Bold,fontSize=17.sp);Text("Scan an employee QR at the entrance",fontSize=12.sp,color=Color.Gray)};Icon(Icons.Default.QrCodeScanner,null,tint=Color(0xFF6554D9),modifier=Modifier.size(32.dp))};Spacer(Modifier.height(14.dp));Button(onClick=onScan,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(15.dp)){Icon(Icons.Default.QrCodeScanner,null);Spacer(Modifier.width(8.dp));Text("Scan employee QR")}}
    Spacer(Modifier.height(12.dp));Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ActionTile("Add employee",Icons.Default.PersonAdd,onAdd,Modifier.weight(1f));ActionTile("Employee list",Icons.Default.Badge,onPeople,Modifier.weight(1f));ActionTile("Reports",Icons.Default.Assessment,onReports,Modifier.weight(1f))}
    Spacer(Modifier.height(17.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Recent attendance",fontSize=17.sp,fontWeight=FontWeight.Bold);Text("Today",fontSize=12.sp,color=Color.Gray)}
    if(logs.isEmpty()) GlassCard(Modifier.fillMaxWidth()){Text("No attendance recorded yet",color=Color.Gray);Text("Scan a registered employee QR to begin.",fontSize=12.sp,color=Color.Gray)} else logs.take(5).forEach{e->EntryRow(e)}
}
@Composable private fun Metric(label:String,value:String,icon:androidx.compose.ui.graphics.vector.ImageVector,modifier:Modifier){GlassCard(modifier){Icon(icon,null,tint=Color(0xFF6554D9));Text(value,fontSize=27.sp,fontWeight=FontWeight.Bold);Text(label,fontSize=11.sp,color=Color.Gray)}}
@Composable private fun ActionTile(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit,modifier:Modifier){GlassCard(modifier.clickable{onClick()}){Icon(icon,null,tint=Color(0xFF6554D9));Spacer(Modifier.height(8.dp));Text(label,fontWeight=FontWeight.SemiBold,fontSize=12.sp)}}
@Composable private fun EmployeesScreen(onAdd:()->Unit,onQr:(String)->Unit){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("Employees",fontSize=25.sp,fontWeight=FontWeight.Bold);Button(onClick=onAdd){Icon(Icons.Default.Add,null);Text("Add")}};Text("Each employee gets a unique QR identity",fontSize=12.sp,color=Color.Gray);Spacer(Modifier.height(12.dp));LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){items(staff){e->GlassCard(Modifier.fillMaxWidth().clickable{onQr(e.id)}){Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFFE8E3FF)),contentAlignment=Alignment.Center){Text(e.name.take(1).uppercase(),fontWeight=FontWeight.Bold,color=Color(0xFF6554D9))};Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(e.name,fontWeight=FontWeight.Bold);Text("${e.id} • ${e.role}",fontSize=11.sp,color=Color.Gray)};Icon(Icons.Default.QrCode2,null,tint=Color(0xFF6554D9))}}}}}
@Composable private fun QrScreen(id:String){val emp=staff.firstOrNull{it.id==id};Text("Employee QR",fontSize=24.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(14.dp));GlassCard(Modifier.fillMaxWidth(),){if(emp!=null){Text(emp.name,fontWeight=FontWeight.Bold,fontSize=20.sp);Text(emp.id,color=Color.Gray);Spacer(Modifier.height(20.dp));val bmp=remember(id){makeQr("YUVA:$id")};Image(bmp.asImageBitmap(),null,Modifier.fillMaxWidth().height(250.dp),contentScale=androidx.compose.ui.layout.ContentScale.Fit);Text("Show this QR at the attendance scanner",fontSize=12.sp,color=Color.Gray)}else Text("Employee not found")}}
private fun makeQr(value:String):Bitmap{val matrix=QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,512,512);val bmp=Bitmap.createBitmap(512,512,Bitmap.Config.RGB_565);for(x in 0 until 512)for(y in 0 until 512)bmp.setPixel(x,y,if(matrix[x,y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE);return bmp}
@Composable private fun ScanScreen(onResult:(String)->Unit){val context= LocalContext.current;var granted by remember{mutableStateOf(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)};val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted=it};LaunchedEffect(Unit){if(!granted)request.launch(Manifest.permission.CAMERA)};Text("QR Scanner",fontSize=25.sp,fontWeight=FontWeight.Bold);Text("Align the employee QR inside the camera view",fontSize=12.sp,color=Color.Gray);Spacer(Modifier.height(14.dp));if(granted){AndroidView(factory={ctx->PreviewView(ctx).also{view->val provider=ProcessCameraProvider.getInstance(ctx);provider.addListener({val camera=provider.get();val preview=Preview.Builder().build().also{it.setSurfaceProvider(view.surfaceProvider)};val analysis=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();val scanner=BarcodeScanning.getClient();analysis.setAnalyzer(Executors.newSingleThreadExecutor()){proxy->val media=proxy.image;if(media==null){proxy.close()}else{scanner.process(InputImage.fromMediaImage(media,proxy.imageInfo.rotationDegrees)).addOnSuccessListener{codes->val raw=codes.firstOrNull()?.rawValue;if(raw!=null&&raw.startsWith("YUVA:")){onResult(raw.removePrefix("YUVA:"))}}.addOnCompleteListener{proxy.close()}}};try{camera.unbindAll();camera.bindToLifecycle(context as ComponentActivity,CameraSelector.DEFAULT_BACK_CAMERA,preview,analysis)}catch(_:Exception){}},ContextCompat.getMainExecutor(ctx))}},modifier=Modifier.fillMaxWidth().height(390.dp).clip(RoundedCornerShape(25.dp)))}else Button(onClick={request.launch(Manifest.permission.CAMERA)}){Text("Allow camera access")};Spacer(Modifier.height(12.dp));Text("Only QR codes created by YUVA are accepted.",fontSize=12.sp,color=Color.Gray)}
@Composable private fun EntryRow(e:Entry){GlassCard(Modifier.fillMaxWidth()){Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.AccountCircle,null,tint=Color(0xFF6554D9),modifier=Modifier.size(34.dp));Spacer(Modifier.width(10.dp));Column(Modifier.weight(1f)){Text(e.name,fontWeight=FontWeight.SemiBold);Text("${e.employeeId} • ${e.checkIn}",fontSize=11.sp,color=Color.Gray)};Text(if(e.late)"Late" else "Present",fontSize=11.sp,color=if(e.late)Color(0xFFB66A00)else Color(0xFF23865B),fontWeight=FontWeight.Bold)}}}
@Composable private fun ReportsScreen(){val context= LocalContext.current;Text("Attendance reports",fontSize=25.sp,fontWeight=FontWeight.Bold);Text("Export recorded check-ins as CSV (Excel compatible)",fontSize=12.sp,color=Color.Gray);Spacer(Modifier.height(15.dp));GlassCard(Modifier.fillMaxWidth()){Text("Attendance summary",fontWeight=FontWeight.Bold);Text("${logs.size} total records",fontSize=25.sp,fontWeight=FontWeight.Bold);Text("${logs.count{it.late}} late entries",fontSize=12.sp,color=Color.Gray);Spacer(Modifier.height(14.dp));Button(onClick={try{val values=ContentValues().apply{put(MediaStore.Downloads.DISPLAY_NAME,"YUVA_Attendance_${now("yyyyMMdd")}.csv");put(MediaStore.Downloads.MIME_TYPE,"text/csv");put(MediaStore.Downloads.RELATIVE_PATH,"Download")};val uri=context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);uri?.let{context.contentResolver.openOutputStream(it)?.bufferedWriter()?.use{w->w.write("Employee ID,Name,Date,Check-in,Late\n");logs.forEach{e->w.write("${e.employeeId},${e.name},${e.date},${e.checkIn},${e.late}\n")}}}}catch(_:Exception){}},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export CSV for Excel")}};Spacer(Modifier.height(15.dp));logs.forEach{EntryRow(it)}}
