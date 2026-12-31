package dev.jewel.voicetotext.asr

/** A gzipped file of the TinyASR model repository; [name] is its name once unpacked. */
data class ModelFile(val name: String, val gzBytes: Long, val gzSha256: String)

/** [code] is the language's name inside [model], which tinyasr needs exactly. */
data class Language(val code: String, val name: String, val model: ModelFile)

object ModelCatalog {
    /** Pinned, so that the sizes and hashes below stay right. */
    const val BASE_URL =
        "https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/"

    /** Tells speech from silence; used with every language. */
    val vad = ModelFile("silero_vad.onnx", 1_936_861, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13")

    /** Splits long transcripts into paragraphs; used with every language. */
    val paragraphs = ModelFile("tinypar.tpar", 714_826, "cc84c450dd4e4fd84932e09f1e4154cced22ce2026a2e949d26ceeca072a4d50")

    val shared = listOf(vad, paragraphs)

    val languages: List<Language> = listOf(
        *model(
            ModelFile("en-ru-uk.tzf", 33_400_935, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
            "en" to "English",
            "ru" to "Russian",
            "uk" to "Ukrainian",
        ),
        *model(
            ModelFile("en-es-it-pt.tzf", 32_201_841, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20"),
            "es" to "Spanish",
            "it" to "Italian",
            "pt" to "Portuguese",
        ),
        *model(
            ModelFile("fr-de.tzf", 32_274_593, "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226"),
            "fr" to "French",
            "de" to "German",
        ),
        *model(
            ModelFile("ar.tzf", 31_288_180, "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"),
            "ar" to "Arabic",
        ),
        *model(
            ModelFile("hi-mr-ur.tzf", 31_845_582, "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed"),
            "hi" to "Hindi",
            "mr" to "Marathi",
            "ur" to "Urdu",
        ),
        *model(
            ModelFile("bn.tzf", 35_834_382, "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791"),
            "bn" to "Bengali",
        ),
        *model(
            ModelFile("zh.tzf", 37_248_428, "533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59"),
            "zh-Hans" to "Chinese (Simplified)",
            "zh-Hant" to "Chinese (Traditional)",
        ),
        *model(
            ModelFile("yue.tzf", 39_728_127, "8e7cce5aed5c546930259bb7f0eb5073b72194c2a403775b5b30e00c32fec29e"),
            "yue" to "Cantonese",
        ),
        *model(
            ModelFile("ja.tzf", 38_764_152, "a45ae9ceefd835f445129186d305162ee40a2c7603b2c8bd762e4a51cbb303d7"),
            "ja" to "Japanese",
        ),
        *model(
            ModelFile("ko.tzf", 37_771_646, "90628502ceb88b0d06f7d47a0d01f2a2c5be7ff5df940050c8a58837396a24f0"),
            "ko" to "Korean",
        ),
        *model(
            ModelFile("id-ms.tzf", 31_307_736, "5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac"),
            "id" to "Indonesian",
            "ms" to "Malay",
        ),
        *model(
            ModelFile("vi.tzf", 36_794_068, "57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe"),
            "vi" to "Vietnamese",
        ),
        *model(
            ModelFile("th-lo.tzf", 36_804_870, "0293cfe94a3a344c308365e348570427d6436f7bcc737da961d69eedc4c2b7d8"),
            "th" to "Thai",
            "lo" to "Lao",
        ),
        *model(
            ModelFile("en-km.tzf", 30_127_841, "3c967ecf85208ef859f8610084df306b844f01a82f072aeda1413f960774d590"),
            "km" to "Khmer",
        ),
        *model(
            ModelFile("my.tzf", 35_838_550, "d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce"),
            "my" to "Burmese",
        ),
        *model(
            ModelFile("tr-az.tzf", 31_313_496, "8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78"),
            "tr" to "Turkish",
            "az" to "Azerbaijani",
        ),
        *model(
            ModelFile("fa.tzf", 35_815_690, "88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f"),
            "fa" to "Persian",
        ),
        *model(
            ModelFile("he.tzf", 37_799_563, "dcda824d137c690816796803af6dfccaab82beb3a1d9387e446803b12aa2d365"),
            "he" to "Hebrew",
        ),
        *model(
            ModelFile("gu-bn-pa-si-or-as.tzf", 38_290_793, "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d"),
            "gu" to "Gujarati",
            "pa" to "Punjabi",
            "si" to "Sinhala",
            "or" to "Odia",
            "as" to "Assamese",
        ),
        *model(
            ModelFile("ta-te-kn-ml.tzf", 38_749_394, "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853"),
            "ta" to "Tamil",
            "te" to "Telugu",
            "kn" to "Kannada",
            "ml" to "Malayalam",
        ),
        *model(
            ModelFile("pl-cs-sk.tzf", 31_813_763, "66ecf9a7b787e9dc77e8b1eb56357e38f309101ea8c531825b34961f8da891fd"),
            "pl" to "Polish",
            "cs" to "Czech",
            "sk" to "Slovak",
        ),
        *model(
            ModelFile("bg-sr-hr-bs-sl-mk.tzf", 36_792_910, "5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189"),
            "bg" to "Bulgarian",
            "sr" to "Serbian (Cyrillic)",
            "sr_latn" to "Serbian (Latin)",
            "hr" to "Croatian",
            "bs" to "Bosnian",
            "sl" to "Slovenian",
            "mk" to "Macedonian",
        ),
        *model(
            ModelFile("nl-sv-no-da-is-af.tzf", 38_278_216, "f3953e13b986071c11fc333ae6d9ca973fc0a67e9364fb5203e4ac7082e8d234"),
            "nl" to "Dutch",
            "sv" to "Swedish",
            "no-Bokmål" to "Norwegian (Bokmål)",
            "no-Nynorsk" to "Norwegian (Nynorsk)",
            "da" to "Danish",
            "is" to "Icelandic",
            "af" to "Afrikaans",
        ),
        *model(
            ModelFile("hu-fi-et.tzf", 37_774_766, "1a9748a89206e1dd0d34111d36e9c26e6ce81118da9258287601adcaaebca353"),
            "hu" to "Hungarian",
            "fi" to "Finnish",
            "et" to "Estonian",
        ),
        *model(
            ModelFile("lt-lv.tzf", 36_807_639, "908d833e27a77289c20ff114b9567e45836d33eb7b79af037df649906b7d6991"),
            "lt" to "Lithuanian",
            "lv" to "Latvian",
        ),
        *model(
            ModelFile("ro-sq.tzf", 36_809_390, "3ded1e7a2330cf38ebabbf1521d90f91ab6f3c32fbf01be009910fc190546d91"),
            "ro" to "Romanian",
            "sq" to "Albanian",
        ),
        *model(
            ModelFile("el.tzf", 35_845_004, "d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361"),
            "el" to "Greek",
        ),
        *model(
            ModelFile("be.tzf", 36_771_925, "550c75a2e67f7d9a8f9a294a30d174ea3d4e6823035ce7905581f034c406f744"),
            "be" to "Belarusian",
        ),
        *model(
            ModelFile("ka-hy.tzf", 36_813_389, "28977ea8f4dae34968e1bc8f717dc8c34773fdbad97e5991c4fa369e22e5d73b"),
            "ka" to "Georgian",
            "hy" to "Armenian",
        ),
        *model(
            ModelFile("kk-ky.tzf", 37_766_858, "9af0bc3bb49824d7c5e02a9f81118b19d5d8984af75479a8ab18e8e0ccc7bd12"),
            "kk" to "Kazakh",
            "ky" to "Kyrgyz",
        ),
        *model(
            ModelFile("uz.tzf", 34_192_838, "28593eb4d94907077162a508c3953913e25ee1ae7e1c49888812e86e4a955546"),
            "uz-Latn" to "Uzbek (Latin)",
            "uz-Cyrl" to "Uzbek (Cyrillic)",
        ),
        *model(
            ModelFile("tg.tzf", 36_742_394, "362f72d70df36b7c7dfeb78b440165d2c3035468dcb39eed0997aa371ebe2f69"),
            "tg" to "Tajik",
        ),
        *model(
            ModelFile("tk.tzf", 36_778_359, "17c8a03f92f6a80f3d20536fea81b685b8fe801f7b2226c767cf0f27fb27c967"),
            "tk" to "Turkmen",
        ),
        *model(
            ModelFile("tt-ba.tzf", 37_754_681, "3417ec872ce7cd9fff0935534a01d788d05b66d5c3e1b6c84f2b46d020442052"),
            "tt" to "Tatar",
            "ba" to "Bashkir",
        ),
        *model(
            ModelFile("ku.tzf", 36_787_158, "142e1985f19571e75761fecd7d40d27d67f6c21090e4245cdebbb28205b08ae8"),
            "ku-Kurmanji" to "Kurdish (Kurmanji)",
            "ku-Sorani" to "Kurdish (Sorani)",
        ),
        *model(
            ModelFile("mn.tzf", 36_715_471, "4ad0c074a4996f2e7de27a96504b5967fb53dc218b1c701c7c7b34d87f50f295"),
            "mn" to "Mongolian",
        ),
        *model(
            ModelFile("am.tzf", 36_730_123, "51a75b6df8bdc1b1d220015c5a9849499dfe63b8e1c59b7e9d4fa5777f6bb827"),
            "am" to "Amharic",
        ),
    ).sortedBy { it.name }

    val default: Language = languages.first { it.code == "en" }

    fun language(code: String?): Language? = languages.find { it.code == code }

    private fun model(file: ModelFile, vararg languages: Pair<String, String>): Array<Language> =
        languages.map { (code, name) -> Language(code, name, file) }.toTypedArray()
}
