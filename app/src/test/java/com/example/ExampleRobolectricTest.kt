package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.repository.OvertimeRepository
import com.example.ui.screens.resolveSafePlayStoreUri
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Overtime Tracker BD", appName)
  }

  @Test
  fun `verify Bangladesh Labor Law double overtime rate calculation`() {
    val basicSalary = 10400.0
    val autoResult = com.example.util.LaborLawCalculator.calculateAutoAllowances(basicSalary)
    // Basic 10,400 / 104 = 100.0 per hour
    assertEquals(100.0, autoResult.otHourlyRate, 0.01)
    // House rent is 50%
    assertEquals(5200.0, autoResult.houseRent, 0.01)
  }

  @Test
  fun `resolveSafePlayStoreUri enforces market or Play Store host`() {
    val pkg = "com.overtime.bd"
    assertEquals(
      "market://details?id=com.overtime.bd",
      resolveSafePlayStoreUri("market://details?id=com.overtime.bd", pkg).toString()
    )
    assertEquals(
      "https://play.google.com/store/apps/details?id=com.overtime.bd",
      resolveSafePlayStoreUri("https://play.google.com/store/apps/details?id=com.overtime.bd", pkg).toString()
    )
    // Untrusted external or script URIs must fall back to safe market:// URI
    assertEquals(
      "market://details?id=com.overtime.bd",
      resolveSafePlayStoreUri("https://evil.example.com/update.apk", pkg).toString()
    )
    assertEquals(
      "market://details?id=com.overtime.bd",
      resolveSafePlayStoreUri("javascript:alert(1)", pkg).toString()
    )
    assertEquals(
      "market://details?id=com.overtime.bd",
      resolveSafePlayStoreUri("   ", pkg).toString()
    )
  }

  @Test
  fun `moveToTrash atomically moves records records tombstones and restore assigns fresh id`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val repo = OvertimeRepository(db, context)

      val ot = OvertimeRecord(
        date = "2026-11-12",
        yearMonth = "2026-11",
        otHours = 4.0,
        hourlyRateSnapshot = 100.0,
        calculatedAmount = 400.0
      )
      repo.insertOrUpdateOvertime(ot)
      val savedOt = db.overtimeDao().getRecordByDate("2026-11-12")!!

      val piece = PieceRateRecord(
        date = "2026-11-12",
        yearMonth = "2026-11",
        itemName = "Collar",
        pieceCount = 50,
        ratePerPiece = 5.0,
        totalAmount = 250.0
      )
      val pieceId = repo.insertPieceRate(piece)
      val savedPiece = db.pieceRateDao().getPieceRecordById(pieceId)!!

      // Move both to trash
      repo.moveOvertimeToTrash(savedOt)
      repo.movePieceRateToTrash(savedPiece)

      assertEquals(null, db.overtimeDao().getRecordByDate("2026-11-12"))
      assertEquals(null, db.pieceRateDao().getPieceRecordById(pieceId))
      val trash = db.trashDao().getAllTrashItems().first()
      assertEquals(2, trash.size)
      assertTrue(repo.getDeletedOtDates().contains("2026-11-12"))
      assertTrue(repo.getDeletedPieceIds().contains(pieceId.toString()))

      // Restore from trash -> tombstones cleared, piece restored without reusing stale id=pieceId
      trash.forEach { repo.restoreTrashItem(it) }
      assertTrue(db.trashDao().getAllTrashItems().first().isEmpty())
      val restoredOt = db.overtimeDao().getRecordByDate("2026-11-12")
      assertEquals(4.0, restoredOt?.otHours ?: 0.0, 0.001)
      assertFalse(repo.getDeletedOtDates().contains("2026-11-12"))

      val restoredPieces = db.pieceRateDao().getPieceRecordsByMonth("2026-11").first()
      assertEquals(1, restoredPieces.size)
      assertNotEquals(pieceId, restoredPieces[0].id)
      assertTrue(repo.getDeletedPieceIds().contains(pieceId.toString()))
      assertFalse(repo.getDeletedPieceIds().contains(restoredPieces[0].id.toString()))

      assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
    } finally {
      db.close()
    }
  }

  @Test
  fun `updateRunningMonthOvertimeRates preserves createdAt and tracks pending delta sync dates`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val repo = OvertimeRepository(db, context)
      val originalCreatedAt = 1700000000000L
      db.overtimeDao().insertRecord(
        OvertimeRecord(
          date = "2026-11-18",
          yearMonth = "2026-11",
          otHours = 2.0,
          hourlyRateSnapshot = 80.0,
          calculatedAmount = 160.0,
          createdAt = originalCreatedAt
        )
      )

      repo.updateRunningMonthOvertimeRates("2026-11", 120.0)

      val updated = db.overtimeDao().getRecordByDate("2026-11-18")!!
      assertEquals(120.0, updated.hourlyRateSnapshot, 0.001)
      assertEquals(240.0, updated.calculatedAmount, 0.001)
      assertEquals(originalCreatedAt, updated.createdAt)
      assertTrue(repo.getPendingOtSyncDates().contains("2026-11-18"))
      assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
    } finally {
      db.close()
    }
  }

  @Test
  fun `localized context loads all 5 languages and falls back to English for unsupported locales`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val enCtx = com.example.util.LanguageManager.getLocalizedContext(context, "en")
    val bnCtx = com.example.util.LanguageManager.getLocalizedContext(context, "bn")
    val hiCtx = com.example.util.LanguageManager.getLocalizedContext(context, "hi")
    val taCtx = com.example.util.LanguageManager.getLocalizedContext(context, "ta")
    val arCtx = com.example.util.LanguageManager.getLocalizedContext(context, "ar")
    val frFallbackCtx = com.example.util.LanguageManager.getLocalizedContext(context, "fr")

    assertEquals("Home", enCtx.getString(R.string.tab_home))
    assertEquals("হোম", bnCtx.getString(R.string.tab_home))
    assertEquals("होम", hiCtx.getString(R.string.tab_home))
    assertEquals("முகப்பு", taCtx.getString(R.string.tab_home))
    assertEquals("الرئيسية", arCtx.getString(R.string.tab_home))
    assertEquals(enCtx.getString(R.string.tab_home), frFallbackCtx.getString(R.string.tab_home))

    assertEquals("Info", enCtx.getString(R.string.tab_info))
    assertEquals("তথ্য", bnCtx.getString(R.string.tab_info))
    assertEquals("जानकारी", hiCtx.getString(R.string.tab_info))
    assertEquals("தகவல்", taCtx.getString(R.string.tab_info))
    assertEquals("معلومات", arCtx.getString(R.string.tab_info))

    // Format strings work safely across all 5 languages without FormatConversionException
    assertFalse(enCtx.getString(R.string.leave_limit_inline_fmt, "2").isBlank())
    assertFalse(bnCtx.getString(R.string.leave_limit_inline_fmt, "২").isBlank())
    assertFalse(hiCtx.getString(R.string.leave_limit_inline_fmt, "2").isBlank())
    assertFalse(taCtx.getString(R.string.leave_limit_inline_fmt, "2").isBlank())
    assertFalse(arCtx.getString(R.string.leave_limit_inline_fmt, "2").isBlank())

    listOf(enCtx, bnCtx, hiCtx, taCtx, arCtx).forEach { ctx ->
      assertFalse(ctx.getString(R.string.info_calc_allowances_breakdown, "1", "2", "3", "4", "5").isBlank())
      assertFalse(ctx.getString(R.string.info_service_rate_per_year_fmt, 14).isBlank())
      assertFalse(ctx.getString(R.string.info_slip_status_underpaid_fmt, "100").isBlank())
      assertFalse(ctx.getString(R.string.info_hub_live_rate_fmt, "৳75").isBlank())
      assertFalse(ctx.getString(R.string.info_back_to_hub).isBlank())
      assertFalse(ctx.getString(R.string.info_law_search_hint).isBlank())
      assertFalse(ctx.getString(R.string.info_copy_summary_btn).isBlank())
      assertFalse(ctx.getString(R.string.info_dock_hub).isBlank())
      assertFalse(ctx.getString(R.string.info_dock_ot).isBlank())
      assertFalse(ctx.getString(R.string.info_dock_grades).isBlank())
      assertFalse(ctx.getString(R.string.info_dock_law).isBlank())
      assertFalse(ctx.getString(R.string.info_dock_slip).isBlank())
      assertFalse(ctx.getString(R.string.info_slip_adjustments_toggle).isBlank())
      assertFalse(ctx.getString(R.string.global_search_hint).isBlank())
      assertFalse(ctx.getString(R.string.global_search_input_placeholder).isBlank())
      assertFalse(ctx.getString(R.string.global_search_matches_fmt, 5).isBlank())
      assertFalse(ctx.getString(R.string.global_search_filter_all).isBlank())
      assertFalse(ctx.getString(R.string.global_search_filter_settings).isBlank())
      assertFalse(ctx.getString(R.string.global_search_filter_records).isBlank())
      assertFalse(ctx.getString(R.string.global_search_filter_info).isBlank())
      assertFalse(ctx.getString(R.string.search_item_piece_record_sub_fmt, "2026-11-15", "50", "৳250").isBlank())
    }

    // Format grade strips legacy words and localizes cleanly
    assertEquals("Grade 4", com.example.util.LanguageManager.formatDisplayGrade(context, "গ্রেড 4", "en"))
    assertEquals("গ্রেড 4", com.example.util.LanguageManager.formatDisplayGrade(context, "Grade 4", "bn"))
    assertEquals("ग्रेड 4", com.example.util.LanguageManager.formatDisplayGrade(context, "Grade 4", "hi"))
  }

  @Test
  fun `global search catalog indexes settings live records and RMG guides across bn and en`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val profile = com.example.data.model.UserProfile(
      userName = "Rahim Uddin",
      companyName = "Apex Knit",
      basicSalary = 7882.0,
      nightBillRate = 100.0,
      tiffinBillRate = 40.0,
      attendanceBonus = 1000.0
    )
    val otRecords = listOf(
      OvertimeRecord(
        id = 11L,
        date = "2026-11-14",
        yearMonth = "2026-11",
        otHours = 3.5,
        hasNightBill = true,
        shiftType = "NIGHT",
        note = "Urgent shipment"
      )
    )
    val pieceRecords = listOf(
      PieceRateRecord(
        id = 21L,
        date = "2026-11-10",
        yearMonth = "2026-11",
        itemName = "Collar Stitching",
        pieceCount = 120,
        ratePerPiece = 4.0,
        totalAmount = 480.0
      )
    )
    val deductions = listOf(
      com.example.data.model.DeductionRecord(
        id = 31L,
        type = "ADVANCE",
        date = "2026-11-05",
        yearMonth = "2026-11",
        amount = 1500.0,
        description = "Medical need"
      )
    )

    val bnCatalog = com.example.util.GlobalSearchEngine.buildCatalog(
      context = context,
      effectiveLang = "bn",
      profile = profile,
      otRecords = otRecords,
      pieceRecords = pieceRecords,
      deductions = deductions,
      hourlyRateFallback = 75.79
    )

    // Single word "ওটি" finds OT settings, calculators, and saved OT record
    val otBnResults = com.example.util.GlobalSearchEngine.search(bnCatalog, "ওটি")
    assertTrue(otBnResults.allMatchesCount >= 3)
    assertTrue(otBnResults.results.any { it.item.id == "rec_ot_11_2026-11-14" })

    // Live Piece & Deduction records searchable by item/description
    val collarResults = com.example.util.GlobalSearchEngine.search(bnCatalog, "Collar")
    assertTrue(collarResults.results.any { it.item.id == "rec_piece_21" })
    val advanceResults = com.example.util.GlobalSearchEngine.search(bnCatalog, "Medical")
    assertTrue(advanceResults.results.any { it.item.id == "rec_ded_31" })

    // Helpline 16357 searchable by English OR Bengali digits
    val helplineResults = com.example.util.GlobalSearchEngine.search(bnCatalog, "16357")
    assertTrue(helplineResults.results.any { it.item.destination == com.example.util.GlobalSearchDestination.DialHelpline("16357") })

    // English catalog also resolves clean matches for maternity law topic
    val enCatalog = com.example.util.GlobalSearchEngine.buildCatalog(
      context = context,
      effectiveLang = "en",
      profile = profile,
      otRecords = otRecords,
      pieceRecords = pieceRecords,
      deductions = deductions,
      hourlyRateFallback = 75.79
    )
    val maternityResults = com.example.util.GlobalSearchEngine.search(enCatalog, "maternity")
    assertTrue(
      maternityResults.results.any {
        it.item.destination == com.example.util.GlobalSearchDestination.OpenInfoWorkspace(
          com.example.util.InfoHubWorkspace.LABOR_LAW,
          lawTopicId = "maternity"
        )
      }
    )
  }

  @Test
  fun testPdfStatementRenderer_multiPageBankStatementSortingAndRtlSupport() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val otRecords = (1..32).map { day ->
      val dayStr = day.toString().padStart(2, '0')
      com.example.data.model.OvertimeRecord(
        id = day.toLong(),
        date = "2026-11-$dayStr",
        yearMonth = "2026-11",
        otHours = if (day % 7 == 0) 0.0 else 2.5,
        hasNightBill = day % 3 == 0,
        hasTiffinBill = day % 2 == 0,
        shiftType = when {
          day == 14 -> "ABSENT"
          day % 7 == 0 -> "WEEKLY_OFF"
          day % 3 == 0 -> "NIGHT"
          else -> "REGULAR"
        },
        note = if (day % 5 == 0) "Line 4 rush shipment" else "",
        hourlyRateSnapshot = 75.79,
        calculatedAmount = if (day % 7 == 0 || day == 14) 0.0 else 189.48
      )
    }.reversed() // Pass unsorted to confirm renderer sorts chronologically 1st -> end

    val pieceRecords = listOf(
      com.example.data.model.PieceRateRecord(
        id = 1L,
        date = "2026-11-18",
        yearMonth = "2026-11",
        itemName = "Collar Attach & Top Stitch",
        pieceCount = 220,
        ratePerPiece = 2.5,
        totalAmount = 550.0,
        note = "Batch A"
      ),
      com.example.data.model.PieceRateRecord(
        id = 2L,
        date = "2026-11-04",
        yearMonth = "2026-11",
        itemName = "Pocket Join",
        pieceCount = 150,
        ratePerPiece = 1.8,
        totalAmount = 270.0
      )
    )

    val deductions = listOf(
      com.example.data.model.DeductionRecord(
        id = 1L,
        type = "APON_BAZAR",
        date = "2026-11-20",
        yearMonth = "2026-11",
        amount = 850.0,
        description = "Rice & oil"
      ),
      com.example.data.model.DeductionRecord(
        id = 2L,
        type = "ADVANCE",
        date = "2026-11-08",
        yearMonth = "2026-11",
        amount = 1500.0,
        description = "Medical"
      )
    )

    val summary = com.example.ui.viewmodel.MonthlySummaryState(
      hourlyOtRate = 75.79,
      totalOtHours = 65.0,
      totalOtAmount = 4926.35,
      nightBillCount = 10,
      tiffinBillCount = 16,
      totalPieceAmount = 820.0,
      dailyAbsentRate = 275.0,
      userName = "Rahim Mia",
      companyName = "Apex Garments Ltd.",
      designation = "Operator",
      grade = "Grade 4",
      workerId = "GM-1042"
    )

    class RecordingPageSession : com.example.util.PdfPageSession {
      val startedPages = mutableListOf<Int>()
      var finishedPages = 0
      private var activeBmp: android.graphics.Bitmap? = null

      override fun beginPage(pageNumber: Int, width: Int, height: Int): android.graphics.Canvas {
        startedPages.add(pageNumber)
        val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        activeBmp = bmp
        return android.graphics.Canvas(bmp)
      }

      override fun endPage() {
        finishedPages++
        activeBmp?.recycle()
        activeBmp = null
      }
    }

    // 1. Bengali multi-page rendering (32 OT + Piece + Deductions must spill beyond page 2)
    val bnCtx = com.example.util.LanguageManager.getLocalizedContext(context, "bn")
    val bnSession = RecordingPageSession()
    val lastPageBn = com.example.util.PdfStatementRenderer.renderBankStatementPages(
      session = bnSession,
      lctx = bnCtx,
      resolvedTag = "bn",
      isRtl = false,
      selectedMonth = "2026-11",
      summary = summary,
      otRecords = otRecords,
      pieceRecords = pieceRecords,
      deductions = deductions,
      startPageNumber = 2
    )
    assertTrue(lastPageBn >= 3)
    assertEquals((2..lastPageBn).toList(), bnSession.startedPages)
    assertEquals(bnSession.startedPages.size, bnSession.finishedPages)

    // 2. Arabic RTL rendering completes cleanly
    val arCtx = com.example.util.LanguageManager.getLocalizedContext(context, "ar")
    val arSession = RecordingPageSession()
    val lastPageAr = com.example.util.PdfStatementRenderer.renderBankStatementPages(
      session = arSession,
      lctx = arCtx,
      resolvedTag = "ar",
      isRtl = true,
      selectedMonth = "2026-11",
      summary = summary,
      otRecords = otRecords.take(8),
      pieceRecords = pieceRecords,
      deductions = deductions,
      startPageNumber = 2
    )
    assertTrue(lastPageAr >= 2)
    assertEquals(arSession.startedPages.size, arSession.finishedPages)

    // 3. Date formatter handles EN and BN cleanly
    val enShort = com.example.util.PdfStatementRenderer.formatStatementShortDate("2026-11-05", "en")
    assertTrue(enShort.contains("05"))
    val bnShort = com.example.util.PdfStatementRenderer.formatStatementShortDate("2026-11-05", "bn")
    assertTrue(bnShort.contains("০৫"))
  }

  @Test
  fun `privacy security manager persists config enforces self healing recovery and roundtrips decoy expenses`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sp = context.getSharedPreferences("privacy_security_prefs", Context.MODE_PRIVATE)
    sp.edit().clear().commit()

    // 1. Default state is OFF
    val initial = com.example.util.PrivacySecurityManager.getConfig(context)
    assertFalse(initial.isEnabled)
    assertFalse(initial.hasConfiguredCode)
    assertFalse(initial.hasConfiguredRecoveryQuestion)
    assertTrue(initial.autoSwitchCoverInRecents)

    // 2. Enabling without secret code must remain OFF (self-healing both on save and on direct prefs corruption)
    com.example.util.PrivacySecurityManager.saveConfig(
      context = context,
      config = initial.copy(isEnabled = true)
    )
    assertFalse(com.example.util.PrivacySecurityManager.getConfig(context).isEnabled)

    sp.edit().putBoolean("privacy_enabled", true).putString("secret_code_hash", "").commit()
    assertFalse(com.example.util.PrivacySecurityManager.getConfig(context).isEnabled)

    // 3. Configure secret code + recovery question & enable Daily Ledger cover
    val codeHash = com.example.util.SecretCodeHasher.hashCode("2580")
    val answerHash = com.example.util.SecurityAnswerHasher.hashAnswer("Comilla")
    com.example.util.PrivacySecurityManager.saveConfig(
      context = context,
      config = com.example.util.PrivacySecurityConfig(
        isEnabled = true,
        coverType = com.example.util.StealthCoverType.EXPENSE_LEDGER,
        autoSwitchCoverInRecents = true,
        neutralNotifications = true,
        secretCodeHash = codeHash,
        securityQuestionCode = com.example.util.SecurityQuestionPreset.HOME_DISTRICT.code,
        securityAnswerHash = answerHash
      )
    )
    val saved = com.example.util.PrivacySecurityManager.getConfig(context)
    assertTrue(saved.isEnabled)
    assertTrue(saved.canEnableSafely)
    assertEquals(com.example.util.StealthCoverType.EXPENSE_LEDGER, saved.coverType)
    assertTrue(com.example.util.SecretCodeHasher.matches("2580", saved.secretCodeHash))
    assertTrue(com.example.util.SecurityAnswerHasher.matches("  comilla ", saved.securityAnswerHash))

    // 4. Forgotten-code recovery resetSecretCode replaces code cleanly without disabling or clearing data
    val newCodeHash = com.example.util.SecretCodeHasher.hashCode("9944")
    com.example.util.PrivacySecurityManager.resetSecretCode(context, newCodeHash)
    val afterReset = com.example.util.PrivacySecurityManager.getConfig(context)
    assertTrue(afterReset.isEnabled)
    assertTrue(com.example.util.SecretCodeHasher.matches("9944", afterReset.secretCodeHash))
    assertFalse(com.example.util.SecretCodeHasher.matches("2580", afterReset.secretCodeHash))

    // 5. disablePrivacySecurity turns OFF cleanly while preserving saved code & recovery question
    com.example.util.PrivacySecurityManager.disablePrivacySecurity(context)
    val disabled = com.example.util.PrivacySecurityManager.getConfig(context)
    assertFalse(disabled.isEnabled)
    assertTrue(disabled.hasConfiguredCode)
    assertTrue(disabled.hasConfiguredRecoveryQuestion)

    // 6. Decoy expense JSON persistence round-trip
    val sampleExpenses = listOf(
      com.example.util.DecoyExpenseEntry(id = 101L, title = "Groceries", amount = 345.5, createdAt = 1790000000000L),
      com.example.util.DecoyExpenseEntry(id = 102L, title = "Bus Fare", amount = 40.0, createdAt = 1790000100000L)
    )
    com.example.util.PrivacySecurityManager.saveDecoyExpenses(context, sampleExpenses)
    val decoded = com.example.util.PrivacySecurityManager.getDecoyExpenses(context)
    assertEquals(2, decoded.size)
    assertEquals("Groceries", decoded[0].title)
    assertEquals(345.5, decoded[0].amount, 0.001)
    assertEquals("Bus Fare", decoded[1].title)

    // 7. Verify all 5 languages have valid Privacy Security, Cover, and Recovery strings
    listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
      val lctx = com.example.util.LanguageManager.getLocalizedContext(context, tag)
      val calcName = lctx.getString(R.string.app_name_calc)
      val ledgerName = lctx.getString(R.string.app_name_ledger)
      assertTrue(calcName.isNotBlank() && calcName.length <= 30)
      assertTrue(ledgerName.isNotBlank() && ledgerName.length <= 30)
      assertFalse(lctx.getString(R.string.privacy_security_title).isBlank())
      assertFalse(lctx.getString(R.string.privacy_security_status_on_fmt, calcName).isBlank())
      assertFalse(lctx.getString(R.string.notif_stealth_title).isBlank())
      assertFalse(lctx.getString(R.string.recovery_sheet_title).isBlank())
      assertFalse(lctx.getString(R.string.recovery_google_account_fmt, "user@example.com").isBlank())
      assertFalse(lctx.getString(R.string.privacy_recovery_how_to_tip).isBlank())
    }
  }

  @Test
  fun appVersionMetadataAndLocalizedFooterFormat() {
    assertEquals(35, BuildConfig.VERSION_CODE)
    assertEquals("1.1.3", BuildConfig.VERSION_NAME)

    val context = ApplicationProvider.getApplicationContext<Context>()
    listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
      val lctx = com.example.util.LanguageManager.getLocalizedContext(context, tag)
      val isBn = com.example.util.LanguageManager.isBengaliDigits(tag)
      val verName = if (isBn) com.example.util.LaborLawCalculator.toBengaliDigits(BuildConfig.VERSION_NAME) else BuildConfig.VERSION_NAME
      val verCode = if (isBn) com.example.util.LaborLawCalculator.toBengaliDigits(BuildConfig.VERSION_CODE.toString()) else BuildConfig.VERSION_CODE.toString()
      val formatted = lctx.getString(
        R.string.settings_app_version_fmt,
        verName,
        verCode
      )
      assertTrue(formatted.isNotBlank())
      if (isBn) {
        assertTrue(formatted.contains("১.১.৩"))
        assertTrue(formatted.contains("৩৫"))
      } else {
        assertTrue(formatted.contains("1.1.3"))
        assertTrue(formatted.contains("35"))
      }
    }
  }
}
