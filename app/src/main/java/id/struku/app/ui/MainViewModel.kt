package id.struku.app.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.struku.app.StruKuApp
import id.struku.app.ai.Ocr
import id.struku.app.data.BackupCodec
import id.struku.app.data.BudgetEntity
import id.struku.app.data.Settings
import id.struku.app.data.Source
import id.struku.app.data.Status
import id.struku.app.data.TransactionEntity
import id.struku.app.billing.Billing
import id.struku.app.cloud.FirebaseSetup
import id.struku.app.cloud.Gemini
import id.struku.app.domain.Ask
import id.struku.app.domain.BudgetAdvisor
import id.struku.app.domain.Redactor
import id.struku.app.domain.SplitBill
import id.struku.app.domain.Bill
import id.struku.app.domain.BillItems
import id.struku.app.domain.ItemSplit
import id.struku.app.security.SecretStore
import id.struku.app.work.Jobs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.FreeTextParser
import id.struku.app.domain.ReceiptParser
import id.struku.app.domain.Rupiah
import id.struku.app.security.BackupCrypto
import id.struku.app.CrashLog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Draf hasil scan yang sedang ditinjau di layar Hasil scan. */
data class ScanDraft(
    val merchant: String,
    val timestamp: Long,
    val amount: Long,
    val itemCount: Int,
    val itemsSum: Long,
    val paymentMethod: String?,
    val category: String,
    val suggestedCategory: String,
    val categoryFromRule: Boolean,
    val uncertain: Set<String>,
    val confidence: Float,
    val lines: List<String>,
    val durationMs: Long,
    val source: Source,
    val matched: TransactionEntity?,
)

sealed interface ScanState {
    data object Idle : ScanState
    data object Reading : ScanState
    data class Ready(val draft: ScanDraft) : ScanState
    data class Failed(val message: String) : ScanState
}

data class ChatMsg(val fromUser: Boolean, val text: String, val breakdown: List<Pair<String, Long>> = emptyList())

data class Toast(val message: String, val undo: (() -> Unit)? = null, val id: Long = System.nanoTime())

class MainViewModel : ViewModel() {
    private val app = StruKuApp.instance
    private val repo = app.repository
    private val prefs = app.prefs

    val settings: StateFlow<Settings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val drafts: StateFlow<List<TransactionEntity>> = repo.drafts.safe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val thisMonth: StateFlow<List<TransactionEntity>> = repo.confirmedInMonth(0).safe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lastMonth: StateFlow<List<TransactionEntity>> = repo.confirmedInMonth(-1).safe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val budgets: StateFlow<List<BudgetEntity>> = repo.budgets.safe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val ruleCount: StateFlow<Int> = repo.ruleCount.safe().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    /** Semua transaksi terkonfirmasi (riwayat, deteksi langganan, saran anggaran). */
    val allConfirmed: StateFlow<List<TransactionEntity>> = repo.confirmed.safe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Google Play Billing untuk Premium; dibuat saat layar Premium pertama kali dibuka. */
    val billing: Billing by lazy { Billing(app).also { it.connect() } }
    val cloudReady: Boolean get() = FirebaseSetup.ready(app)

    /** Rute yang diminta dari luar (widget, tile, notifikasi). Dikonsumsi oleh StruKuRoot. */
    private val _pendingRoute = MutableStateFlow<String?>(null)
    val pendingRoute: StateFlow<String?> = _pendingRoute.asStateFlow()
    fun openRoute(route: String?) { if (route != null) _pendingRoute.value = route }
    fun consumeRoute() { _pendingRoute.value = null }

    private val _scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _typeChat = MutableStateFlow(
        listOf(ChatMsg(false, "Ketik seperti chat. Pisahkan dengan koma. Awali \"+\" untuk pemasukan, misalnya \"+gaji 7jt\"."))
    )
    val typeChat: StateFlow<List<ChatMsg>> = _typeChat.asStateFlow()

    private val _assistantChat = MutableStateFlow(
        listOf(ChatMsg(false, "Tanya apa saja soal uangmu, bahasa sehari-hari juga boleh, mis. \"kmrn abis brp?\". Angka selalu dihitung dari data di HP ini."))
    )
    val assistantChat: StateFlow<List<ChatMsg>> = _assistantChat.asStateFlow()

    private val _toast = MutableStateFlow<Toast?>(null)
    val toast: StateFlow<Toast?> = _toast.asStateFlow()

    /** Rute tujuan yang diminta dari luar layar (misalnya setelah share screenshot). */
    private val _navigate = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val navigate = _navigate.asSharedFlow()

    /** Error di coroutine tidak boleh menutup aplikasi: catat, lalu beri tahu pengguna lewat toast. */
    private val guard = CoroutineExceptionHandler { _, e ->
        CrashLog.note("viewmodel", e)
        _toast.value = Toast("Terjadi kesalahan: ${e.message ?: e.javaClass.simpleName}")
    }

    private fun launchSafe(block: suspend CoroutineScope.() -> Unit): Job = viewModelScope.launch(guard, block = block)

    /** null = belum diketahui (memuat), true = layar kunci tampil. */
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()

    init {
        launchSafe { if (_locked.value == null) _locked.value = prefs.current().biometricLock }
        // Setiap kali transaksi bulan ini berubah: perbarui widget dan cek peringatan anggaran.
        launchSafe {
            var first = true
            thisMonth.collectLatest {
                if (first) { first = false; return@collectLatest }
                delay(1_500)
                Jobs.checkBudgetsNow(app)
            }
        }
        // Status langganan Premium disegarkan diam-diam saat aplikasi dibuka.
        launchSafe { delay(4_000); billing }
    }

    override fun onCleared() {
        runCatching { billing.close() }
        super.onCleared()
    }

    fun setLocked(v: Boolean) { _locked.value = v }

    fun showToast(msg: String, undo: (() -> Unit)? = null) { _toast.value = Toast(msg, undo) }
    fun dismissToast() { _toast.value = null }

    // ---------- Onboarding ----------
    /** Simpan onboarding dulu sampai benar-benar tertulis, baru jalankan [then]. Penting karena Android
     *  bisa memulai ulang proses aplikasi saat izin akses notifikasi diberikan. */
    fun finishOnboarding(name: String, goal: String, apps: Set<String>, then: () -> Unit = {}) = launchSafe {
        prefs.finishOnboarding(name.trim(), goal, apps)
        then()
    }

    // ---------- Scan struk & screenshot ----------
    /** Paket Gratis: 30 scan per bulan. */
    private fun quotaExceeded(): Boolean {
        val s = settings.value ?: return false
        if (s.isPremium) return false
        val used = if (s.scanMonthKey == Dates.monthKey(System.currentTimeMillis())) s.scansThisMonth else 0
        return used >= FREE_SCANS
    }

    private fun failQuota() {
        _scan.value = ScanState.Failed(QUOTA_MESSAGE)
    }

    fun processImage(context: Context, uri: Uri, source: Source) {
        if (quotaExceeded()) return failQuota()
        _scan.value = ScanState.Reading
        launchSafe {
            val started = System.currentTimeMillis()
            try {
                val lines = withContext(Dispatchers.IO) { Ocr.readLines(context.applicationContext, uri) }
                if (lines.isEmpty()) {
                    _scan.value = ScanState.Failed("Tidak ada teks yang terbaca. Coba foto lebih dekat dengan cahaya cukup.")
                    return@launchSafe
                }
                buildDraft(lines, source, started)
            } catch (e: Exception) {
                _scan.value = ScanState.Failed("Gagal membaca gambar: ${e.message ?: "kesalahan tidak dikenal"}")
            }
        }
    }

    /** Struk panjang (2–3 foto) atau beberapa halaman dari Document Scanner: digabung jadi satu struk. */
    fun processImages(context: Context, uris: List<Uri>, source: Source) {
        if (uris.size == 1) return processImage(context, uris.first(), source)
        if (uris.isEmpty()) return
        if (quotaExceeded()) return failQuota()
        _scan.value = ScanState.Reading
        launchSafe {
            val started = System.currentTimeMillis()
            try {
                val pages = withContext(Dispatchers.IO) { uris.map { Ocr.readLines(context.applicationContext, it) } }
                val lines = ReceiptParser.mergePages(pages)
                if (lines.isEmpty()) {
                    _scan.value = ScanState.Failed("Tidak ada teks yang terbaca dari ${uris.size} foto.")
                    return@launchSafe
                }
                buildDraft(lines, source, started)
            } catch (e: Exception) {
                _scan.value = ScanState.Failed("Gagal membaca gambar: ${e.message ?: "kesalahan tidak dikenal"}")
            }
        }
    }

    /** Struk contoh, untuk onboarding dan emulator tanpa kamera. */
    fun useSampleReceipt() {
        _scan.value = ScanState.Reading
        launchSafe { buildDraft(ReceiptParser.SAMPLE, Source.STRUK, System.currentTimeMillis()) }
    }

    private suspend fun buildDraft(lines: List<String>, source: Source, started: Long) {
        val offline = settings.value?.offlineMode ?: true
        val (r, llmCategory) = app.extractor(offline).extract(lines)
        val (localCat, fromRule) = repo.categorize(r.merchant, lines.joinToString(" "))
        // Aturan hasil koreksi pengguna selalu menang; saran LLM hanya menggantikan tebakan kata kunci.
        val cat = if (!fromRule && llmCategory != null) llmCategory else localCat
        val matched = repo.findDuplicate(r.total, r.timestamp)?.takeIf { it.source == Source.NOTIF }
        prefs.countScan(Dates.monthKey(System.currentTimeMillis()))
        _scan.value = ScanState.Ready(
            ScanDraft(
                merchant = r.merchant, timestamp = r.timestamp, amount = r.total,
                itemCount = r.itemCount, itemsSum = r.itemsSum, paymentMethod = r.paymentMethod,
                category = cat, suggestedCategory = cat, categoryFromRule = fromRule,
                uncertain = r.uncertain, confidence = r.confidence, lines = r.lines,
                durationMs = System.currentTimeMillis() - started, source = source, matched = matched,
            )
        )
    }

    fun updateScan(transform: (ScanDraft) -> ScanDraft) = _scan.update { s ->
        if (s is ScanState.Ready) ScanState.Ready(transform(s.draft)) else s
    }

    fun resetScan() { _scan.value = ScanState.Idle }

    /** "Benar, simpan" (konfirmasi) atau simpan sebagai draf ke kotak masuk. */
    fun saveScan(confirm: Boolean, then: ((Long) -> Unit)? = null) {
        val d = (scan.value as? ScanState.Ready)?.draft ?: return
        launchSafe {
            val items = ItemSplit.encode(BillItems.billFrom(d.lines, d.amount))
            val tx = TransactionEntity(
                amount = d.amount, merchant = d.merchant, category = d.category, timestamp = d.timestamp,
                source = d.source, confidence = if (d.uncertain.isEmpty()) d.confidence else minOf(d.confidence, .9f),
                paymentMethod = d.paymentMethod, itemCount = d.itemCount, uncertainFields = d.uncertain.joinToString(","),
                items = items,
            )
            var savedId = 0L
            if (d.category != d.suggestedCategory) repo.learn(d.merchant, d.category)
            if (confirm && d.matched != null) {
                // Struk dan notifikasi untuk pembelian yang sama digabung jadi satu transaksi.
                repo.confirm(
                    d.matched.copy(
                        merchant = d.merchant, category = d.category, itemCount = d.itemCount,
                        note = "Digabung dengan ${d.source.label.lowercase()}", items = items,
                    )
                )
                savedId = d.matched.id
                showToast("Tersimpan, digabung dengan notifikasi ${d.matched.sourceApp ?: ""}".trim())
            } else if (confirm) {
                savedId = repo.addConfirmed(tx)
                if (then == null) showToast("${d.merchant} ${Rupiah.format(d.amount)} tersimpan")
            } else {
                savedId = repo.addDraft(tx)
                showToast("Masuk ke kotak masuk")
            }
            resetScan()
            if (savedId > 0) then?.invoke(savedId)
        }
    }

    /** Beberapa screenshot sekaligus dari share sheet: langsung jadi draf. */
    fun handleShared(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) {
            processImage(context, uris.first(), Source.SCREENSHOT)
            openRoute(Routes.RESULT)
            return
        }
        launchSafe {
            val offline = settings.value?.offlineMode ?: true
            var ok = 0
            for (u in uris) {
                runCatching {
                    val lines = withContext(Dispatchers.IO) { Ocr.readLines(context.applicationContext, u) }
                    if (lines.isEmpty()) return@runCatching
                    val (r, llmCategory) = app.extractor(offline).extract(lines)
                    if (r.total > 0) {
                        val (localCat, fromRule) = repo.categorize(r.merchant, lines.joinToString(" "))
                        val cat = if (!fromRule && llmCategory != null) llmCategory else localCat
                        val items = ItemSplit.encode(BillItems.billFrom(r.lines, r.total))
                        repo.addDraft(
                            TransactionEntity(
                                amount = r.total, merchant = r.merchant, category = cat, timestamp = r.timestamp,
                                source = Source.SCREENSHOT, confidence = r.confidence, paymentMethod = r.paymentMethod,
                                itemCount = r.itemCount, uncertainFields = r.uncertain.joinToString(","),
                                items = items,
                            )
                        )
                        ok++
                    }
                }
            }
            showToast("$ok dari ${uris.size} screenshot jadi draf")
            openRoute(Routes.INBOX)
        }
    }

    // ---------- Kotak masuk ----------
    fun confirmDraft(t: TransactionEntity) = launchSafe {
        repo.confirm(t)
        showToast("${t.merchant} dikonfirmasi", undo = { launchSafe { repo.update(t) } })
    }

    fun confirmAllConfident() = launchSafe {
        val list = drafts.value.filter { it.confidence >= .95f && it.duplicateOfId == null }
        list.forEach { repo.confirm(it) }
        showToast("${list.size} draf yakin dikonfirmasi")
    }

    /** Simpan hasil edit. Kategori yang dikoreksi menjadi aturan merchant berikutnya. */
    fun saveEdit(original: TransactionEntity, edited: TransactionEntity, confirm: Boolean) = launchSafe {
        if (edited.category != original.category && !edited.isIncome) repo.learn(edited.merchant, edited.category)
        // Rincian split bill bisa berubah di layar lain selama layar edit terbuka: pakai yang terbaru.
        val items = repo.get(edited.id)?.items ?: edited.items
        val final = edited.copy(uncertainFields = "", confidence = 1f, items = items)
        if (confirm) repo.confirm(final) else repo.update(final)
        showToast(if (edited.category != original.category) "Tersimpan. Aturan baru: ${edited.merchant} = ${Categories.byId(edited.category).label}" else "Tersimpan")
    }

    fun deleteTx(t: TransactionEntity) = launchSafe {
        repo.delete(t.id)
        showToast("Dihapus", undo = { launchSafe { repo.restore(t) } })
    }

    fun mergeDuplicate(t: TransactionEntity) = launchSafe { repo.mergeDuplicate(t); showToast("Digabung jadi satu transaksi") }
    fun splitDuplicate(t: TransactionEntity) = launchSafe { repo.splitDuplicate(t); showToast("Dipisah, dua transaksi berbeda") }

    suspend fun getTx(id: Long): TransactionEntity? = repo.get(id)

    // ---------- Ketik bebas ----------
    fun submitFreeText(text: String) {
        if (text.isBlank()) return
        _typeChat.update { it + ChatMsg(true, text) }
        val items = FreeTextParser.parse(text)
        launchSafe {
            if (items.isEmpty()) {
                _typeChat.update { it + ChatMsg(false, "Nominalnya belum ketemu. Coba \"kopi 25k\" atau \"parkir lima ribu\".") }
                return@launchSafe
            }
            val now = System.currentTimeMillis()
            val autoConfirm = settings.value?.autoConfirmHigh ?: false
            var draftCount = 0
            var confirmedCount = 0
            for (i in items) {
                val (cat, fromRule) = if (i.isIncome) Categories.PEMASUKAN.id to true else repo.categorize(i.description)
                val id = repo.addDraft(
                    TransactionEntity(
                        amount = i.amount, isIncome = i.isIncome, merchant = i.description, category = cat,
                        timestamp = now, source = Source.KETIK,
                        confidence = if (fromRule || i.confident) .97f else .85f,
                        paymentMethod = if (i.isIncome) null else "Tunai",
                    ),
                    autoConfirmHigh = autoConfirm,
                )
                if (repo.get(id)?.status == Status.CONFIRMED) confirmedCount++ else draftCount++
            }
            val summary = when {
                confirmedCount == 0 -> "$draftCount draf masuk kotak masuk."
                draftCount == 0 -> "$confirmedCount transaksi langsung tersimpan ke riwayat."
                else -> "$draftCount draf masuk kotak masuk, $confirmedCount langsung tersimpan ke riwayat."
            }
            _typeChat.update {
                it + ChatMsg(
                    false,
                    summary,
                    items.map { i -> "${i.description} · ${i.category.label}" to i.amount },
                )
            }
        }
    }

    // ---------- Asisten ----------
    private val _aiNote = MutableStateFlow<String?>(null)
    /** Keterangan bila AI cloud gagal (App Check, model, kuota, internet); null bila normal. */
    val aiNote: StateFlow<String?> = _aiNote.asStateFlow()

    /**
     * Tanya StruKu. Bila mode offline mati dan Firebase terpasang, Gemini memahami pertanyaan (jadi kueri JSON);
     * kalau tidak, pemahaman offline [Ask.parse]. Angka selalu dihitung dari transaksi di HP.
     */
    fun ask(question: String) {
        if (question.isBlank()) return
        _assistantChat.update { it + ChatMsg(true, question) }
        launchSafe {
            val s = settings.value
            val now = System.currentTimeMillis()
            val all = repo.confirmedSince(0)
            val merchants = all.map { it.merchant }.distinct()
            val local = Ask.parse(question, merchants, now)
            var spec = local
            var note: String? = null
            if (s != null && !s.offlineMode && cloudReady) {
                when (val r = Gemini.generate(app, Ask.prompt(Redactor.redact(question), now), timeoutMs = 10_000)) {
                    is Gemini.Result.Ok -> {
                        val ai = Ask.fromJson(r.text, merchants, now)
                        // Gemini ragu tapi pemahaman offline yakin: pakai yang offline.
                        if (ai != null && ai.metric != Ask.Metric.UNKNOWN) spec = ai
                        _aiNote.value = null
                    }
                    is Gemini.Result.Fail -> {
                        note = r.failure.explain
                        _aiNote.value = r.failure.explain
                    }
                }
            }
            val budgets = repo.budgetsOnce().associate { it.category to it.limitAmount }
            val a = Ask.answer(spec, Ask.Data(all, budgets, now))
            val text = if (note == null) a.text else "${a.text}\n\n⚠ $note Pertanyaan ini dipahami secara offline."
            _assistantChat.update { it + ChatMsg(false, text, a.breakdown) }
        }
    }

    // ---------- Anggaran ----------
    fun setBudget(category: String, limit: Long) = launchSafe { repo.setBudget(category, limit) }

    /** Terapkan saran anggaran otomatis. */
    fun applySuggestions(list: List<BudgetAdvisor.Suggestion>) = launchSafe {
        list.forEach { repo.setBudget(it.category, it.limit) }
        showToast("${list.size} anggaran diterapkan dari polamu")
    }

    fun setBudgetAlerts(v: Boolean) = launchSafe { prefs.setBudgetAlerts(v) }

    // ---------- Bagi tagihan ----------
    fun splitBill(t: TransactionEntity, people: Int) = launchSafe {
        val r = SplitBill.split(t.amount, people)
        val note = listOf(t.note, SplitBill.note(t.amount, people, r)).filter { it.isNotBlank() }.joinToString(" · ")
        repo.update(t.copy(amount = r.myShare, note = note))
        showToast("Bagianmu ${Rupiah.format(r.myShare)}. Teman berutang ${Rupiah.format(r.othersOwe)}", undo = { launchSafe { repo.update(t) } })
    }

    /** Struk contoh Bakso Pak Man untuk mencoba split bill per item. */
    fun useSplitSample() {
        _scan.value = ScanState.Reading
        launchSafe { buildDraft(BillItems.SAMPLE, Source.STRUK, System.currentTimeMillis()) }
    }

    /** Simpan rincian item dan orang yang ikut (tanpa mengubah nominal). */
    fun saveBill(t: TransactionEntity, bill: Bill) = launchSafe { repo.update(t.copy(items = ItemSplit.encode(bill))) }

    /**
     * Nominal transaksi diganti bagianku; total struk dan bagian teman dicatat di catatan.
     * Rincian item tetap disimpan supaya split bisa dibuka lagi.
     */
    fun settleItemSplit(t: TransactionEntity, bill: Bill) = launchSafe {
        val shares = ItemSplit.compute(bill)
        val mine = shares.first().total
        val others = shares.drop(1).joinToString(", ") { "${it.name} ${Rupiah.format(it.total)}" }
        val note = listOf(t.note.substringBefore(SPLIT_NOTE).trim(), "$SPLIT_NOTE ${Rupiah.format(bill.grandTotal)}: $others")
            .filter { it.isNotBlank() }.joinToString(" · ")
        repo.update(t.copy(amount = mine, note = note, items = ItemSplit.encode(bill)))
        showToast("Bagianmu ${Rupiah.format(mine)}. Teman berutang ${Rupiah.format(bill.grandTotal - mine)}", undo = { launchSafe { repo.update(t) } })
    }

    // ---------- Premium ----------
    fun buyPremium(activity: android.app.Activity) {
        if (!billing.buy(activity)) showToast("Langganan belum bisa dibeli. Produk Premium belum aktif di Google Play.")
    }
    fun setPremiumDebug(v: Boolean) = launchSafe { prefs.setPremiumDebug(v) }

    // ---------- Backup otomatis ----------
    /** Simpan tujuan + kata sandi (terbungkus Keystore), jadwalkan, lalu langsung backup sekali. */
    fun configureAutoBackup(context: Context, uri: Uri, password: String, days: Int) = launchSafe {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        SecretStore.put(app, Jobs.BACKUP_PASSWORD, password)
        prefs.setAutoBackup(uri.toString(), days)
        Jobs.scheduleBackup(app, days)
        Jobs.backupNow(app)
        showToast("Backup otomatis aktif, ${if (days == 1) "setiap hari" else "setiap minggu"}")
    }

    fun setAutoBackupDays(days: Int) = launchSafe {
        val s = prefs.current()
        prefs.setAutoBackup(if (days == 0) null else s.autoBackupUri, days)
        if (days == 0) SecretStore.put(app, Jobs.BACKUP_PASSWORD, null)
        Jobs.scheduleBackup(app, days)
        showToast(if (days == 0) "Backup otomatis dimatikan" else "Jadwal backup diubah")
    }

    fun backupNow() { Jobs.backupNow(app); showToast("Backup dimulai") }

    fun setCrashReports(v: Boolean) = launchSafe { prefs.setCrashReports(v); FirebaseSetup.setCrashReporting(app, v) }

    // ---------- Privasi & data ----------
    fun setOffline(v: Boolean) = launchSafe { prefs.setOffline(v) }
    fun setAutoConfirm(v: Boolean) = launchSafe { prefs.setAutoConfirm(v) }
    fun setBiometric(v: Boolean) = launchSafe { prefs.setBiometric(v) }
    fun setAllowedApps(v: Set<String>) = launchSafe { prefs.setAllowedApps(v) }

    fun exportCsv(context: Context, uri: Uri) = launchSafe {
        val csv = repo.exportCsv()
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) } != null
            }.getOrDefault(false)
        }
        showToast(if (ok) "CSV tersimpan" else "Gagal menyimpan CSV")
    }

    /** Backup terenkripsi ke file pilihan pengguna, misalnya folder Google Drive (F-09). */
    fun exportBackup(context: Context, uri: Uri, password: String) = launchSafe {
        val ok = runCatching {
            val snapshot = repo.backupSnapshot(settings.value?.userName ?: "")
            withContext(Dispatchers.Default) {
                val enc = BackupCrypto.encrypt(BackupCodec.encode(snapshot), password.toCharArray())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(enc) } ?: error("Tidak bisa menulis file")
                }
            }
            snapshot.transactions.size
        }
        showToast(ok.fold({ "Backup tersimpan: $it transaksi, terenkripsi" }, { "Backup gagal: ${it.message}" }))
    }

    /** Pulihkan dari file backup. Data di HP ini diganti isi backup. */
    fun importBackup(context: Context, uri: Uri, password: String) = launchSafe {
        val result = runCatching {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Tidak bisa membuka file")
            }
            val backup = withContext(Dispatchers.Default) { BackupCodec.decode(BackupCrypto.decrypt(bytes, password.toCharArray())) }
            repo.restore(backup)
            if (backup.userName.isNotBlank()) prefs.setUserName(backup.userName)
            backup.transactions.size
        }
        showToast(result.fold({ "Dipulihkan: $it transaksi" }, { "Gagal memulihkan: ${it.message}" }))
    }

    fun wipeAll() = launchSafe {
        repo.wipeAll()
        prefs.reset()
        Jobs.scheduleBackup(app, 0)
        SecretStore.put(app, Jobs.BACKUP_PASSWORD, null)
        showToast("Semua data di HP ini sudah dihapus")
    }

    /** Data contoh persona Rina, supaya dashboard bisa dicoba tanpa menunggu transaksi nyata. */
    fun loadDemoData() = launchSafe {
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        val start = Dates.monthRange(now).first
        val days = ((now - start) / day).toInt().coerceAtLeast(1)
        val samples = listOf(
            Triple("GoFood", Categories.MAKAN.id, 48_000L),
            Triple("Indomaret", Categories.BELANJA.id, 87_400L),
            Triple("GoRide", Categories.TRANSPORT.id, 18_000L),
            Triple("Parkir", Categories.TRANSPORT.id, 5_000L),
            Triple("Warung Bu Sri", Categories.MAKAN.id, 22_000L),
            Triple("Alfamart", Categories.BELANJA.id, 54_300L),
        )
        var i = 0
        for (d in 0 until days) for (k in 0 until 2) {
            val s = samples[(i++) % samples.size]
            repo.addConfirmed(
                TransactionEntity(
                    amount = s.third, merchant = s.first, category = s.second,
                    timestamp = start + d * day + (9 + k * 4) * 60 * 60 * 1000L, source = Source.MANUAL,
                )
            )
        }
        // Kopi Senja 12× bulan ini: tempat favorit di Rekap.
        repeat(12) { k ->
            repo.addConfirmed(
                TransactionEntity(
                    amount = 28_000, merchant = "Kopi Senja", category = Categories.MAKAN.id,
                    timestamp = start + (k.toLong() * days * day) / 12 + 8 * 60 * 60 * 1000L, source = Source.NOTIF, sourceApp = "GoPay", paymentMethod = "GoPay",
                )
            )
        }
        // Langganan & cicilan rutin tiga bulan terakhir: Netflix, Spotify, Paylater.
        for (m in 0..2) {
            val base = start - m * 30L * day
            repo.addConfirmed(TransactionEntity(amount = 65_000, merchant = "Netflix", category = Categories.HIBURAN.id, timestamp = base + day, source = Source.NOTIF, sourceApp = "BCA"))
            repo.addConfirmed(TransactionEntity(amount = 54_990, merchant = "Spotify", category = Categories.HIBURAN.id, timestamp = base + 2 * day, source = Source.NOTIF, sourceApp = "GoPay"))
            repo.addConfirmed(TransactionEntity(amount = 412_500, merchant = "Kredivo Paylater", category = Categories.TAGIHAN.id, timestamp = base + 3 * day, source = Source.NOTIF, sourceApp = "Kredivo"))
        }
        // Makan bareng di Bakso Pak Man, siap dicoba split bill per menu.
        val bakso = BillItems.billFrom(BillItems.SAMPLE, 119_600).let { b ->
            b.copy(
                people = listOf(ItemSplit.ME, "Dimas", "Sari"),
                items = b.items.mapIndexed { i, it -> it.copy(people = when (i) { 0 -> listOf(0, 2); 1 -> listOf(1); 2 -> listOf(0, 1, 2); else -> listOf(1) }) },
            )
        }
        repo.addConfirmed(
            TransactionEntity(
                amount = 119_600, merchant = "Bakso Pak Man", category = Categories.MAKAN.id, timestamp = now - 2 * 3_600_000,
                source = Source.STRUK, paymentMethod = "Tunai", itemCount = bakso.items.size, items = ItemSplit.encode(bakso),
            )
        )
        repo.addConfirmed(TransactionEntity(amount = 7_000_000, isIncome = true, merchant = "Gaji", category = Categories.PEMASUKAN.id, timestamp = start, source = Source.MANUAL))
        repo.addDraft(TransactionEntity(amount = 25_000, merchant = "Kopi Kenangan", category = Categories.MAKAN.id, timestamp = now - 60_000, source = Source.NOTIF, sourceApp = "GoPay", paymentMethod = "GoPay", confidence = .98f))
        repo.addDraft(TransactionEntity(amount = 25_000, merchant = "Kopi Kenangan", category = Categories.MAKAN.id, timestamp = now, source = Source.STRUK, confidence = .9f, itemCount = 1))
        repo.addDraft(TransactionEntity(amount = 15_000, merchant = "Bakso", category = Categories.MAKAN.id, timestamp = now - 3_600_000, source = Source.KETIK, confidence = .97f, paymentMethod = "Tunai"))
        repo.addDraft(TransactionEntity(amount = 112_500, merchant = "Toko Sinar", category = Categories.LAINNYA.id, timestamp = now - 7_200_000, source = Source.SCREENSHOT, confidence = .72f, uncertainFields = "merchant"))
        // Total anggaran Rp2.350.000.
        repo.setBudget(Categories.MAKAN.id, 1_200_000)
        repo.setBudget(Categories.BELANJA.id, 650_000)
        repo.setBudget(Categories.TRANSPORT.id, 500_000)
        showToast("Data contoh dimuat")
    }
}

/** Flow database yang gagal (misalnya file database rusak) dicatat, bukan menutup aplikasi. */
private fun <T> Flow<T>.safe(): Flow<T> = catch { e -> CrashLog.note("flow", e) }

const val FREE_SCANS = 30
const val SPLIT_NOTE = "Split per item dari"

const val QUOTA_MESSAGE = "Kuota 30 scan gratis bulan ini sudah habis. Buka Premium untuk scan tanpa batas, atau catat lewat Ketik cepat."

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val INBOX = "inbox"
    const val SCAN = "scan"
    const val RESULT = "result"
    const val TYPE = "type"
    const val BUDGET = "budget"
    const val ASSISTANT = "assistant"
    const val PRIVACY = "privacy"
    const val EDIT = "edit/{id}"
    const val HISTORY = "history"
    const val PREMIUM = "premium"
    const val WRAPPED = "wrapped"
    const val SUBSCRIPTIONS = "subscriptions"
    const val SPLIT = "split/{id}"
    fun edit(id: Long) = "edit/$id"
    fun split(id: Long) = "split/$id"
}
