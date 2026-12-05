package com.example.data

object DefaultCatalog {

    val defaultNetworks: List<NetworkDoc> = listOf(
        NetworkDoc(
            id = "MTN",
            code = "MTN",
            name = "MTN Nigeria",
            active = true,
            dataEnabled = true,
            airtimeEnabled = true,
            providerConnected = false,
            catalogPublic = true
        ),
        NetworkDoc(
            id = "AIRTEL",
            code = "AIRTEL",
            name = "Airtel Nigeria",
            active = true,
            dataEnabled = true,
            airtimeEnabled = true,
            providerConnected = false,
            catalogPublic = true
        ),
        NetworkDoc(
            id = "GLO",
            code = "GLO",
            name = "Globacom (Glo)",
            active = true,
            dataEnabled = true,
            airtimeEnabled = true,
            providerConnected = false,
            catalogPublic = true
        ),
        NetworkDoc(
            id = "9MOBILE",
            code = "9MOBILE",
            name = "9mobile",
            active = true,
            dataEnabled = true,
            airtimeEnabled = true,
            providerConnected = false,
            catalogPublic = true
        )
    )

    /** Sample reference catalog seeded into Firestore by Super Admin. Provider costs & selling prices are editable in Admin Portal. */
    val defaultDataPlans: List<DataPlanDoc> = listOf(
        // MTN
        DataPlanDoc(id = "mtn_sme_500mb", networkCode = "MTN", planCode = "MTN-SME-500", name = "MTN 500MB SME", dataVolume = "500MB", validity = "30 Days", planType = "SME", providerCostKobo = 13500L, sellingPriceKobo = 16000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "mtn_sme_1gb", networkCode = "MTN", planCode = "MTN-SME-1GB", name = "MTN 1GB SME", dataVolume = "1GB", validity = "30 Days", planType = "SME", providerCostKobo = 26000L, sellingPriceKobo = 30000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "mtn_sme_2gb", networkCode = "MTN", planCode = "MTN-SME-2GB", name = "MTN 2GB SME", dataVolume = "2GB", validity = "30 Days", planType = "SME", providerCostKobo = 52000L, sellingPriceKobo = 59000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "mtn_sme_5gb", networkCode = "MTN", planCode = "MTN-SME-5GB", name = "MTN 5GB SME", dataVolume = "5GB", validity = "30 Days", planType = "SME", providerCostKobo = 130000L, sellingPriceKobo = 145000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "mtn_cg_10gb", networkCode = "MTN", planCode = "MTN-CG-10GB", name = "MTN 10GB Corporate", dataVolume = "10GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 265000L, sellingPriceKobo = 290000L, active = true, catalogPublic = true),

        // AIRTEL
        DataPlanDoc(id = "airtel_cg_500mb", networkCode = "AIRTEL", planCode = "AIR-CG-500", name = "Airtel 500MB Corporate", dataVolume = "500MB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 14500L, sellingPriceKobo = 17000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "airtel_cg_1gb", networkCode = "AIRTEL", planCode = "AIR-CG-1GB", name = "Airtel 1GB Corporate", dataVolume = "1GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 28000L, sellingPriceKobo = 32000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "airtel_cg_2gb", networkCode = "AIRTEL", planCode = "AIR-CG-2GB", name = "Airtel 2GB Corporate", dataVolume = "2GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 56000L, sellingPriceKobo = 63000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "airtel_gift_5gb", networkCode = "AIRTEL", planCode = "AIR-GF-5GB", name = "Airtel 5GB Gifting", dataVolume = "5GB", validity = "30 Days", planType = "GIFTING", providerCostKobo = 140000L, sellingPriceKobo = 155000L, active = true, catalogPublic = true),

        // GLO
        DataPlanDoc(id = "glo_cg_500mb", networkCode = "GLO", planCode = "GLO-CG-500", name = "Glo 500MB Corporate", dataVolume = "500MB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 13500L, sellingPriceKobo = 16000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "glo_cg_1gb", networkCode = "GLO", planCode = "GLO-CG-1GB", name = "Glo 1GB Corporate", dataVolume = "1GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 26500L, sellingPriceKobo = 30000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "glo_cg_3gb", networkCode = "GLO", planCode = "GLO-CG-3GB", name = "Glo 3GB Corporate", dataVolume = "3GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 79000L, sellingPriceKobo = 88000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "glo_gift_10gb", networkCode = "GLO", planCode = "GLO-GF-10GB", name = "Glo 10GB Gifting", dataVolume = "10GB", validity = "30 Days", planType = "GIFTING", providerCostKobo = 255000L, sellingPriceKobo = 280000L, active = true, catalogPublic = true),

        // 9MOBILE
        DataPlanDoc(id = "9mobile_cg_500mb", networkCode = "9MOBILE", planCode = "9MB-CG-500", name = "9mobile 500MB Corporate", dataVolume = "500MB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 9500L, sellingPriceKobo = 12000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "9mobile_cg_1gb", networkCode = "9MOBILE", planCode = "9MB-CG-1GB", name = "9mobile 1GB Corporate", dataVolume = "1GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 18500L, sellingPriceKobo = 22000L, active = true, catalogPublic = true),
        DataPlanDoc(id = "9mobile_cg_2gb", networkCode = "9MOBILE", planCode = "9MB-CG-2GB", name = "9mobile 2GB Corporate", dataVolume = "2GB", validity = "30 Days", planType = "CORPORATE", providerCostKobo = 37000L, sellingPriceKobo = 43000L, active = true, catalogPublic = true)
    )

    val defaultProviders: List<VtuProviderDoc> = listOf(
        VtuProviderDoc(
            id = "vtu_primary",
            name = "Primary VTU Aggregator",
            category = "VTU",
            baseUrl = "",
            environment = "DEMO",
            configured = false,
            active = false,
            notes = "Connect legitimate Nigerian VTU API via backend proxy. Never embed private API keys in APK."
        ),
        VtuProviderDoc(
            id = "paystack_gateway",
            name = "Paystack Nigeria",
            category = "PAYMENT",
            baseUrl = "https://api.paystack.co",
            environment = "DEMO",
            configured = false,
            active = false,
            notes = "Requires backend webhook & /transaction/verify/{reference} integration before crediting real wallets."
        ),
        VtuProviderDoc(
            id = "flutterwave_gateway",
            name = "Flutterwave v3",
            category = "PAYMENT",
            baseUrl = "https://api.flutterwave.com/v3",
            environment = "DEMO",
            configured = false,
            active = false,
            notes = "Requires backend webhook & /transactions/{id}/verify before crediting real wallets."
        ),
        VtuProviderDoc(
            id = "sms_gateway",
            name = "SMS Notification Gateway",
            category = "SMS",
            baseUrl = "",
            environment = "DEMO",
            configured = false,
            active = false,
            notes = "Optional Termii / Twilio server-side SMS alert integration."
        ),
        VtuProviderDoc(
            id = "whatsapp_cloud",
            name = "WhatsApp Business Cloud",
            category = "WHATSAPP",
            baseUrl = "",
            environment = "DEMO",
            configured = false,
            active = false,
            notes = "Optional WhatsApp transaction receipt & alert integration."
        )
    )
}
