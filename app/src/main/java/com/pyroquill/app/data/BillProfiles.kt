package com.pyroquill.app.data

data class BillProfile(
    val category: String,
    val title: String,
    val shortName: String,
    val idLabel: String,
    val periodLabel: String,
    val amountLabel: String,
    val preferredOrder: List<String>
)

object BillProfiles {
    val profiles: Map<String, BillProfile> = mapOf(
        "PLN_PASCA" to BillProfile(
            "PLN_PASCA",
            "STRUK PEMBAYARAN TAGIHAN LISTRIK PASCABAYAR",
            "PLN PASCABAYAR",
            "IDPEL",
            "BL/TH",
            "RP TAG PLN",
            listOf("TARIF/DAYA", "BL/TH", "STAND METER", "LEMBAR", "RP TAG", "DENDA")
        ),
        "PLN_NONTAGLIS" to BillProfile(
            "PLN_NONTAGLIS",
            "STRUK PEMBAYARAN PLN NON TAGIHAN LISTRIK",
            "PLN NON-TAGLIS",
            "NO REGISTRASI",
            "PERIODE",
            "TAGIHAN",
            listOf("JENIS TRANSAKSI", "TGL REGISTRASI", "IDPEL")
        ),
        "PDAM" to BillProfile(
            "PDAM",
            "STRUK PEMBAYARAN TAGIHAN AIR",
            "PDAM",
            "NO PEL",
            "PERIODE",
            "TAGIHAN",
            listOf("ALAMAT", "GOLONGAN", "STAND METER", "PEMAKAIAN", "LEMBAR", "DENDA")
        ),
        "PGN" to BillProfile(
            "PGN",
            "STRUK PEMBAYARAN TAGIHAN GAS",
            "PGN / GAS",
            "NO PEL",
            "PERIODE",
            "TAGIHAN",
            listOf("STAND METER", "PEMAKAIAN", "LEMBAR")
        ),
        "BPJS_KES" to BillProfile(
            "BPJS_KES",
            "STRUK PEMBAYARAN BPJS KESEHATAN",
            "BPJS KESEHATAN",
            "NO VA",
            "PERIODE",
            "IURAN",
            listOf("JML PESERTA", "JML BULAN", "CABANG")
        ),
        "BPJS_TK" to BillProfile(
            "BPJS_TK",
            "STRUK PEMBAYARAN BPJS KETENAGAKERJAAN",
            "BPJS TK",
            "NO KPJ",
            "PERIODE",
            "IURAN",
            listOf("PROGRAM", "JKK", "JKM", "JHT")
        ),
        "TELKOM" to BillProfile(
            "TELKOM",
            "STRUK PEMBAYARAN TELKOM / INDIHOME",
            "TELKOM",
            "NO PEL",
            "PERIODE",
            "TAGIHAN",
            listOf("LEMBAR")
        ),
        "INTERNET" to BillProfile(
            "INTERNET",
            "STRUK PEMBAYARAN INTERNET",
            "INTERNET",
            "NO PEL",
            "PERIODE",
            "TAGIHAN",
            listOf("PAKET")
        ),
        "TV_KABEL" to BillProfile(
            "TV_KABEL",
            "STRUK PEMBAYARAN TV BERLANGGANAN",
            "TV KABEL",
            "NO PEL",
            "PERIODE",
            "TAGIHAN",
            listOf("PAKET")
        ),
        "SELULER" to BillProfile(
            "SELULER",
            "STRUK PEMBAYARAN PASCABAYAR SELULER",
            "SELULER PASCA",
            "NO HP",
            "PERIODE",
            "TAGIHAN",
            emptyList()
        ),
        "PULSA" to BillProfile(
            "PULSA",
            "STRUK PEMBELIAN PULSA / PAKET DATA",
            "PULSA / DATA",
            "NO HP",
            "MASA AKTIF",
            "HARGA",
            listOf("PRODUK", "PAKET", "NOMINAL", "SN")
        ),
        "PAKET_DATA" to BillProfile(
            "PAKET_DATA",
            "STRUK PEMBELIAN PAKET DATA",
            "PAKET DATA",
            "NO HP",
            "MASA AKTIF",
            "HARGA",
            listOf("PAKET", "PRODUK", "KUOTA", "MASA AKTIF", "NOMINAL", "SN")
        ),
        "EWALLET" to BillProfile(
            "EWALLET",
            "STRUK TOP UP SALDO",
            "TOP UP SALDO",
            "NO TUJUAN",
            "PERIODE",
            "NOMINAL",
            listOf("PRODUK", "NOMINAL", "SN")
        ),
        "GAME" to BillProfile(
            "GAME",
            "STRUK PEMBELIAN VOUCHER",
            "VOUCHER",
            "ID AKUN",
            "PERIODE",
            "HARGA",
            listOf("PRODUK", "KODE VOUCHER", "SN")
        ),
        "MULTIFINANCE" to BillProfile(
            "MULTIFINANCE",
            "STRUK PEMBAYARAN ANGSURAN",
            "ANGSURAN",
            "NO KONTRAK",
            "PERIODE",
            "ANGSURAN",
            listOf("PLATFORM", "ANGSURAN KE", "TENOR", "JATUH TEMPO", "DENDA")
        ),
        "PAYLATER" to BillProfile(
            "PAYLATER",
            "STRUK PEMBAYARAN PAYLATER / PINJAMAN",
            "PAYLATER",
            "NO KONTRAK",
            "PERIODE",
            "TAGIHAN",
            listOf("ANGSURAN KE", "JATUH TEMPO", "DENDA")
        ),
        "KARTU_KREDIT" to BillProfile(
            "KARTU_KREDIT",
            "STRUK PEMBAYARAN KARTU KREDIT",
            "KARTU KREDIT",
            "NO KARTU",
            "PERIODE",
            "PEMBAYARAN",
            listOf("BANK", "JATUH TEMPO")
        ),
        "ASURANSI" to BillProfile(
            "ASURANSI",
            "STRUK PEMBAYARAN PREMI ASURANSI",
            "ASURANSI",
            "NO POLIS",
            "PERIODE",
            "PREMI",
            listOf("PRODUK", "JATUH TEMPO")
        ),
        "PBB" to BillProfile(
            "PBB",
            "STRUK PEMBAYARAN PBB",
            "PBB",
            "NOP",
            "TAHUN PAJAK",
            "PBB",
            listOf("TAHUN PAJAK", "LOKASI", "LUAS TANAH", "LUAS BANGUNAN", "DENDA")
        ),
        "SAMSAT" to BillProfile(
            "SAMSAT",
            "STRUK PEMBAYARAN PAJAK KENDARAAN",
            "PAJAK KENDARAAN",
            "NO POLISI",
            "MASA BERLAKU",
            "PAJAK",
            listOf("MERK/TYPE", "MASA BERLAKU", "PKB", "SWDKLLJ", "DENDA")
        ),
        "PAJAK" to BillProfile(
            "PAJAK",
            "STRUK PEMBAYARAN PAJAK / RETRIBUSI",
            "PAJAK",
            "NO OBJEK",
            "PERIODE",
            "PAJAK",
            listOf("JENIS PAJAK", "LOKASI")
        ),
        "PENDIDIKAN" to BillProfile(
            "PENDIDIKAN",
            "STRUK PEMBAYARAN PENDIDIKAN",
            "PENDIDIKAN",
            "NIS/NIM",
            "PERIODE",
            "TAGIHAN",
            listOf("SEKOLAH", "KELAS", "JENIS BIAYA")
        ),
        "ZAKAT" to BillProfile(
            "ZAKAT",
            "STRUK PEMBAYARAN ZAKAT / DONASI",
            "ZAKAT / DONASI",
            "NO PEL",
            "PERIODE",
            "NOMINAL",
            listOf("PROGRAM", "LEMBAGA")
        ),
        "LAINNYA" to BillProfile(
            "LAINNYA",
            "STRUK PEMBAYARAN TAGIHAN",
            "TAGIHAN",
            "NO PELANGGAN",
            "PERIODE",
            "TAGIHAN",
            emptyList()
        )
    )

    private val TELKOM_WORD_REGEX = Regex("(^|[^A-Z0-9])(?:INDIHOME|TELKOM)([^A-Z0-9]|$)")

    private val keywordRules: List<Pair<String, List<String>>> = listOf(
        "PLN_NONTAGLIS" to listOf("NONTAGLIS", "NON TAGLIS"),
        "PLN_PASCA" to listOf("PASCABAYAR", "PLN"),
        "BPJS_TK" to listOf("KETENAGAKERJAAN", "BPJS TK", "BPJSTK"),
        "BPJS_KES" to listOf("BPJS"),
        "PDAM" to listOf("PDAM", "PERUMDA", "AIR MINUM", "PAM "),
        "PGN" to listOf("PGN", "GAS"),
        "SELULER" to listOf("HALO", "MATRIX", "PRIORITAS", "PASCA"),
        "TV_KABEL" to listOf("TRANSVISION", "K-VISION", "KVISION", "MNC VISION", "INDOVISION", "NEX PARABOLA", "TV KABEL"),
        "INTERNET" to listOf("BIZNET", "FIRST MEDIA", "MYREPUBLIC", "ICONNET", "CBN", "OXYGEN", "MNC PLAY", "INTERNET BILL", "TAGIHAN INTERNET", "INTERNET"),
        "EWALLET" to listOf("DANA", "OVO", "GOPAY", "SHOPEEPAY", "LINKAJA", "E-TOLL", "ETOLL", "E-MONEY", "EMONEY", "FLAZZ", "BRIZZI", "TAPCASH", "TOP UP", "TOPUP"),
        "GAME" to listOf("VOUCHER", "DIAMOND", "UC ", "STEAM", "GOOGLE PLAY"),
        "PAYLATER" to listOf("KREDIVO", "AKULAKU", "HOME CREDIT", "INDODANA", "PAYLATER", "SPAYLATER"),
        "MULTIFINANCE" to listOf("FIF", "ADIRA", "WOM", "BAF", "MEGA FINANCE", "MCF", "OTO", "FINANCE", "ANGSURAN", "CICILAN"),
        "KARTU_KREDIT" to listOf("KARTU KREDIT", "CREDIT CARD"),
        "ASURANSI" to listOf("ASURANSI", "PREMI", "PRUDENTIAL", "ALLIANZ", "AXA"),
        "PBB" to listOf("PBB"),
        "SAMSAT" to listOf("SAMSAT", "PKB", "KENDARAAN"),
        "PAJAK" to listOf("PAJAK", "RETRIBUSI", "BPHTB"),
        "PENDIDIKAN" to listOf("SPP", "SEKOLAH", "KULIAH", "UKT", "UNIVERSITAS", "PENDIDIKAN"),
        "ZAKAT" to listOf("ZAKAT", "INFAQ", "INFAK", "SEDEKAH", "DONASI", "BAZNAS")
    )

    fun isMobilePrepaid(category: String?): Boolean {
        return category?.trim()?.uppercase() in setOf("PAKET_DATA", "PULSA")
    }

    fun get(category: String?): BillProfile {
        val key = category?.trim()?.uppercase().orEmpty()
        return profiles[key] ?: profiles.getValue("LAINNYA")
    }

    fun inferCategory(serviceName: String?, explicitCategory: String? = null): String {
        val explicit = explicitCategory?.trim()?.uppercase().orEmpty()
        val haystack = " ${serviceName.orEmpty().uppercase()} "
        val inferred = inferFromHaystack(haystack)

        if (explicit in profiles && explicit != "LAINNYA") {
            val shouldOverrideMobile = explicit in setOf("INTERNET", "TELKOM", "EWALLET") &&
                (inferred == "PAKET_DATA" || (explicit == "TELKOM" && inferred == "PULSA" && haystack.contains("TELKOMSEL")))
            return if (shouldOverrideMobile) inferred else explicit
        }
        return if (inferred != "LAINNYA") inferred else if (explicit in profiles) explicit else "LAINNYA"
    }

    private fun inferFromHaystack(haystack: String): String {
        if (listOf("PLN_NONTAGLIS" to listOf("NONTAGLIS", "NON TAGLIS"), "PLN_PASCA" to listOf("PASCABAYAR", "PLN"))
            .any { (_, keys) -> keys.any { haystack.contains(it) } }
        ) {
            return if (haystack.contains("NONTAGLIS") || haystack.contains("NON TAGLIS")) "PLN_NONTAGLIS" else "PLN_PASCA"
        }
        if (listOf("HALO", "MATRIX", "PRIORITAS", "PASCA").any { haystack.contains(it) }) return "SELULER"
        if (MobileProductHelper.isLikelyMobileData(haystack)) return "PAKET_DATA"
        if (MobileProductHelper.hasMobileOperatorKeyword(haystack)) return "PULSA"
        if (!haystack.contains("TELKOMSEL") && TELKOM_WORD_REGEX.containsMatchIn(haystack)) return "TELKOM"
        for ((cat, keys) in keywordRules) {
            if (keys.any { haystack.contains(it) }) return cat
        }
        return "LAINNYA"
    }

    fun orderedDetails(category: String?, details: List<BillDetailRow>): List<BillDetailRow> {
        val order = get(category).preferredOrder.map { it.uppercase() }
        return details.withIndex()
            .sortedWith(compareBy({ row ->
                val idx = order.indexOf(row.value.label.uppercase())
                if (idx == -1) 999 else idx
            }, { it.index }))
            .map { it.value }
    }
}
