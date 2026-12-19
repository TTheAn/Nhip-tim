package com.nhiptim.app

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.net.HttpURLConnection
import java.net.URL
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

data class Ban(val id: String, val ts: Long, val bpm: Int)

class MainActivity : ComponentActivity() {
    private val NEN = 0xFF1B1112.toInt(); private val BE = 0xFF291C1D.toInt(); private val BE2 = 0xFF382829.toInt()
    private val HONG = 0xFFFFB2BF.toInt(); private val TREN_HONG = 0xFF5F0F26.toInt()
    private val XANH = 0xFF4FD8DC.toInt(); private val HOPHACH = 0xFFFFB95C.toInt()
    private val CHU = 0xFFF5DDDD.toInt(); private val CHU2 = 0xFFC6AAAA.toInt()
    private val THOI_GIAN = 10000L; private val TOI_THIEU = 5000L
    private fun dp(x: Float) = x * resources.displayMetrics.density
    private fun dpi(x: Int) = dp(x.toFloat()).toInt()

    private val prefs by lazy { getSharedPreferences("nt", Context.MODE_PRIVATE) }
    private fun nap(): MutableList<Ban> {
        val r = mutableListOf<Ban>()
        try { val a = JSONArray(prefs.getString("ls", "[]")); for (i in 0 until a.length()) { val o = a.getJSONObject(i); r.add(Ban(o.getString("id"), o.getLong("ts"), o.getInt("bpm"))) } } catch (_: Exception) {}
        return r
    }
    private fun luu(h: List<Ban>) { prefs.edit().putString("ls", toJson(h)).apply() }
    private fun toJson(h: List<Ban>) = JSONArray().also { a -> h.forEach { a.put(JSONObject().put("id", it.id).put("ts", it.ts).put("bpm", it.bpm)) } }.toString(1)
    private fun toCsv(h: List<Ban>) = "\uFEFFthoi_diem,bpm\n" + h.joinToString("\n") { "${SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date(it.ts))},${it.bpm}" }

    inner class Ring(c: Context) : View(c) {
        var tien = 0f; var chu = "--"; var nhip = 1f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tim = Path().apply { moveTo(50f, 88f); cubicTo(10f, 58f, 0f, 35f, 8f, 20f); cubicTo(18f, 0f, 42f, 2f, 50f, 24f); cubicTo(58f, 2f, 82f, 0f, 92f, 20f); cubicTo(100f, 35f, 90f, 58f, 50f, 88f); close() }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val r = RectF(dp(6f), dp(6f), w - dp(6f), w - dp(6f))
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(6f); p.color = BE2; cv.drawOval(r, p)
            p.color = XANH; p.strokeCap = Paint.Cap.ROUND; cv.drawArc(r, -90f, 360f * tien, false, p)
            cv.save(); cv.translate(w / 2, w / 2 + dp(4f)); cv.scale(nhip, nhip); val k = w * 0.62f / 100f; cv.scale(k, k); cv.translate(-50f, -44f)
            p.style = Paint.Style.FILL; p.color = 0xFFFF3B5C.toInt(); cv.drawPath(tim, p); cv.restore()
            p.color = 0xFFFFFFFF.toInt(); p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = dp(44f); cv.drawText(chu, w / 2, w / 2 + dp(14f), p)
            p.textSize = dp(13f); cv.drawText("BPM", w / 2, w / 2 + dp(34f), p)
        }
    }
    inner class Song(c: Context) : View(c) {
        var d: List<Double> = emptyList()
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = HONG; strokeWidth = dp(3f); style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(cv: Canvas) {
            if (d.size < 3) return
            val mn = d.min(); val r = maxOf(d.max() - mn, 1e-6); val path = Path()
            d.forEachIndexed { i, v -> val x = i * width / (d.size - 1f); val y = height - dp(8f) - ((v - mn) / r).toFloat() * (height - dp(16f)); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            cv.drawPath(path, p)
        }
    }

    private lateinit var ring: Ring; private lateinit var song: Song; private lateinit var goiY: TextView
    private lateinit var khungKetQua: LinearLayout; private lateinit var kqChu: TextView
    private lateinit var trangDo: LinearLayout; private lateinit var trangLs: ScrollView
    private lateinit var btnCapNhat: Button; private var urlMoi: String? = null
    private lateinit var thongKe: TextView; private lateinit var dsBox: LinearLayout
    private var provider: ProcessCameraProvider? = null
    private var dangDo = false; private var batDau = 0L
    private val tt = mutableListOf<Long>(); private val vv = mutableListOf<Double>()
    private var ketQua: Pair<Int, Double>? = null
    private fun bump(f: Float, c: Float) = Math.exp(-Math.pow(((f - c) / 0.07), 2.0)).toFloat()
    private val xung = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 850; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { val f = it.animatedValue as Float; ring.nhip = 1f + 0.12f * bump(f, 0.08f) + 0.07f * bump(f, 0.3f); ring.invalidate() }
    }

    private val xinQuyen = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) moCamera() else toast("Cần cấp quyền camera để đo") }
    private val taoJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> u?.let { contentResolver.openOutputStream(it)?.use { o -> o.write(toJson(nap()).toByteArray()) }; toast("Đã xuất JSON") } }
    private val taoCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> u?.let { contentResolver.openOutputStream(it)?.use { o -> o.write(toCsv(nap()).toByteArray()) }; toast("Đã xuất CSV") } }
    private val chonFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        u?.let {
            try {
                val a = JSONArray(contentResolver.openInputStream(it)!!.bufferedReader().readText()); val h = nap(); val co = h.map { x -> x.id }.toSet(); var them = 0
                for (i in 0 until a.length()) { val o = a.getJSONObject(i); val id = o.getString("id"); if (id !in co) { h.add(Ban(id, o.getLong("ts"), o.getInt("bpm"))); them++ } }
                luu(h.sortedByDescending { x -> x.ts }); veLichSu(); toast("Đã nhập $them bản ghi mới")
            } catch (_: Exception) { toast("Tệp không hợp lệ") }
        }
    }
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    private fun chu(t: String, sz: Float, mau: Int, dam: Boolean = false) = TextView(this).apply { text = t; textSize = sz; setTextColor(mau); gravity = Gravity.CENTER; if (dam) typeface = Typeface.DEFAULT_BOLD }
    private fun nut(t: String, nen: Int, mau: Int, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 15f; setTextColor(mau); setPadding(dpi(20), dpi(14), dpi(20), dpi(14))
        background = GradientDrawable().apply { setColor(nen); cornerRadius = dp(24f) }; setOnClickListener { f() }
    }
    private fun hang(vararg v: View) = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; v.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dpi(4), dpi(4), dpi(4), dpi(4)) }) } }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val goc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(NEN); fitsSystemWindows = true }
        ring = Ring(this).apply { setOnClickListener { if (dangDo) dung() else xinQuyen.launch(Manifest.permission.CAMERA) } }
        song = Song(this).apply { background = GradientDrawable().apply { setColor(BE); cornerRadius = dp(28f) } }
        goiY = chu("Chạm vào trái tim, đặt ngón tay phủ kín camera sau và đèn flash", 15f, CHU2)
        kqChu = chu("", 22f, CHU, true)
        khungKetQua = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(dpi(16), dpi(16), dpi(16), dpi(16))
            background = GradientDrawable().apply { setColor(BE); cornerRadius = dp(28f) }
            addView(kqChu); addView(nut("Lưu vào lịch sử", HONG, TREN_HONG) { luuKetQua() })
        }
        trangDo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dpi(20), dpi(16), dpi(20), dpi(16))
            addView(goiY); addView(ring, LinearLayout.LayoutParams(dpi(260), dpi(260)).apply { topMargin = dpi(12) })
            addView(song, LinearLayout.LayoutParams(-1, dpi(80)).apply { topMargin = dpi(12); bottomMargin = dpi(12) }); addView(khungKetQua, LinearLayout.LayoutParams(-1, -2))
        }
        btnCapNhat = nut("Kiểm tra cập nhật", BE2, CHU) { val u = urlMoi; if (u != null) taiVaCai(u) else kiemTraCapNhat() }
        thongKe = chu("", 16f, CHU, true); dsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        trangLs = ScrollView(this).apply {
            visibility = View.GONE
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dpi(16), dpi(16), dpi(16), dpi(16))
                addView(thongKe)
                addView(hang(nut("Tải xuống JSON", BE2, CHU) { taoJson.launch("nhiptim-lichsu.json") }, nut("Tải xuống CSV", BE2, CHU) { taoCsv.launch("nhiptim-lichsu.csv") }))
                addView(nut("Tải lên lịch sử (JSON)", BE2, CHU) { chonFile.launch(arrayOf("*/*")) })
                addView(btnCapNhat)
                addView(dsBox)
            })
        }
        val noi = FrameLayout(this).apply { addView(trangDo); addView(trangLs) }
        val thanh = hang(nut("Đo", HONG, TREN_HONG) { chuyen(true) }, nut("Lịch sử", BE2, CHU) { chuyen(false) }).apply { setPadding(dpi(12), dpi(8), dpi(12), dpi(12)) }
        goc.addView(noi, LinearLayout.LayoutParams(-1, 0, 1f)); goc.addView(thanh)
        setContentView(goc)
    }
    private fun chuyen(do_: Boolean) { trangDo.visibility = if (do_) View.VISIBLE else View.GONE; trangLs.visibility = if (do_) View.GONE else View.VISIBLE; if (!do_) veLichSu() }

    private fun moCamera() {
        tt.clear(); vv.clear(); batDau = 0; ketQua = null; khungKetQua.visibility = View.GONE; ring.chu = "--"; ring.tien = 0f; ring.invalidate()
        val f = ProcessCameraProvider.getInstance(this)
        f.addListener({
            val p = f.get(); provider = p
            val an = ImageAnalysis.Builder().setTargetResolution(Size(320, 240)).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            an.setAnalyzer(Executors.newSingleThreadExecutor()) { img ->
                val pl = img.planes[0]; val b = pl.buffer; val rs = pl.rowStride; val ps = pl.pixelStride
                var r = 0L; var g = 0L; var n = 0
                for (y in img.height / 4 until img.height * 3 / 4) for (x in img.width / 4 until img.width * 3 / 4) { val o = y * rs + x * ps; r += b.get(o).toInt() and 0xFF; g += b.get(o + 1).toInt() and 0xFF; n++ }
                val t = SystemClock.elapsedRealtime(); img.close()
                runOnUiThread { if (dangDo && n > 0) nhanMau(r.toDouble() / n, g.toDouble() / n, t) }
            }
            p.unbindAll(); val cam = p.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, an)
            cam.cameraControl.enableTorch(true); dangDo = true; xung.start()
        }, ContextCompat.getMainExecutor(this))
    }
    private fun nhanMau(r: Double, g: Double, t: Long) {
        if (!(r > 130 && r > g * 1.6)) { tt.clear(); vv.clear(); batDau = 0; ring.tien = 0f; ring.invalidate(); goiY.text = "Đặt ngón tay phủ kín camera sau và đèn flash"; return }
        if (batDau == 0L) batDau = t
        tt.add(t); vv.add(r); song.d = vv.takeLast(150); song.invalidate()
        val qua = t - batDau; ring.tien = minOf(1f, qua / THOI_GIAN.toFloat())
        goiY.text = "Giữ yên ngón tay… ${maxOf(0, (THOI_GIAN - qua + 999) / 1000)}s"
        var tam: Pair<Int, Double>? = null
        if (qua >= TOI_THIEU && tt.size % 15 == 0) { tam = Dsp.uocLuong(tt, vv); tam?.let { ring.chu = it.first.toString() } }
        ring.invalidate()
        if (qua >= THOI_GIAN || (tam != null && tam.second >= 0.9)) {
            val e = tam ?: Dsp.uocLuong(tt, vv); dung()
            if (e == null) { goiY.text = "Tín hiệu yếu, hãy thử lại"; return }
            ketQua = e; ring.chu = e.first.toString(); ring.invalidate()
            kqChu.text = "Kết quả: ${e.first} BPM · độ tin cậy " + (if (e.second > .8) "cao" else if (e.second > .6) "trung bình" else "thấp")
            goiY.text = "Hoàn tất"; khungKetQua.visibility = View.VISIBLE
        }
    }
    private fun dung() { dangDo = false; xung.cancel(); ring.nhip = 1f; ring.invalidate(); provider?.unbindAll() }
    private fun luuKetQua() {
        val e = ketQua ?: return; val h = nap()
        h.add(0, Ban(java.lang.Long.toString(System.currentTimeMillis(), 36), System.currentTimeMillis(), e.first))
        luu(h); ketQua = null; khungKetQua.visibility = View.GONE; toast("Đã lưu vào lịch sử")
    }
    private fun veLichSu() {
        val h = nap(); val b = h.map { it.bpm }
        thongKe.text = if (b.isEmpty()) "Chưa có dữ liệu" else "Trung bình ${b.average().toInt()} · Thấp nhất ${b.min()} · Cao nhất ${b.max()}"
        dsBox.removeAllViews()
        val dk = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN"))
        h.forEach { x ->
            dsBox.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dpi(16), dpi(12), dpi(8), dpi(12))
                background = GradientDrawable().apply { setColor(BE); cornerRadius = dp(20f) }
                addView(chu("${x.bpm}", 28f, HONG, true), LinearLayout.LayoutParams(dpi(70), -2))
                addView(chu(dk.format(Date(x.ts)), 15f, CHU2).apply { gravity = Gravity.START }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(nut("×", BE2, CHU2) { luu(nap().filter { y -> y.id != x.id }); veLichSu() })
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(8) })
        }
    }
    private fun maHienTai(): String = try {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        java.io.FileInputStream(applicationInfo.sourceDir).use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n <= 0) break; md.update(b, 0, n) } }
        md.digest().take(8).joinToString("") { "%02x".format(it) }
    } catch (_: Exception) { "" }
    private fun kiemTraCapNhat() {
        val repo = getString(R.string.gh_repo)
        if (repo.isEmpty()) { toast("Bản này chưa gắn với kho GitHub"); return }
        btnCapNhat.text = "Đang kiểm tra…"
        Thread {
            try {
                val c = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 20000; c.setRequestProperty("Accept", "application/vnd.github+json")
                val a = JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("assets").getJSONObject(0)
                val m = Regex("NhipTim-([0-9a-f]{16})\\.apk").find(a.getString("name"))
                runOnUiThread {
                    if (m != null && m.groupValues[1] != maHienTai()) { urlMoi = a.getString("browser_download_url"); btnCapNhat.text = "Có bản mới — Cập nhật ngay" }
                    else { urlMoi = null; btnCapNhat.text = "Kiểm tra cập nhật"; toast("Đang dùng bản mới nhất") }
                }
            } catch (e: Exception) { runOnUiThread { btnCapNhat.text = "Kiểm tra cập nhật"; toast("Không kiểm tra được: ${e.message}") } }
        }.start()
    }
    private fun taiVaCai(u: String) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))); toast("Bật 'Cho phép từ nguồn này' rồi bấm cập nhật lại"); return
        }
        btnCapNhat.text = "Đang tải 0%"
        Thread {
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 30000
                val total = c.contentLengthLong
                val pi = packageManager.packageInstaller
                val sp = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                val id = pi.createSession(sp); val s = pi.openSession(id)
                c.inputStream.use { i -> s.openWrite("nhiptim.apk", 0, if (total > 0) total else -1).use { o ->
                    val b = ByteArray(65536); var xong = 0L; var cuoi = -1
                    while (true) {
                        val n = i.read(b); if (n <= 0) break
                        o.write(b, 0, n); xong += n
                        if (total > 0) { val pt = (xong * 100 / total).toInt(); if (pt != cuoi && pt % 5 == 0) { cuoi = pt; runOnUiThread { btnCapNhat.text = "Đang tải $pt%" } } }
                    }
                    s.fsync(o)
                } }
                val fl = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                s.commit(PendingIntent.getBroadcast(this, id, Intent(this, InstallReceiver::class.java), fl).intentSender); s.close()
                runOnUiThread { btnCapNhat.text = "Đang cài đặt…" }
            } catch (e: Exception) { runOnUiThread { btnCapNhat.text = "Có bản mới — Cập nhật ngay"; toast("Lỗi tải: ${e.message}") } }
        }.start()
    }
    override fun onStop() { super.onStop(); if (dangDo) dung() }
}
