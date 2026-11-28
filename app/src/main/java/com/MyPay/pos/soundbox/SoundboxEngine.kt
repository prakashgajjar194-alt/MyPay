package com.MyPay.pos.soundbox

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sin

data class SoundboxAnnouncement(
    val title: String,
    val spokenText: String,
    val timestamp: Long = System.currentTimeMillis()
)

class SoundboxEngine(
    private val context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    private val _currentAnnouncement = MutableStateFlow<SoundboxAnnouncement?>(null)
    val currentAnnouncement: StateFlow<SoundboxAnnouncement?> = _currentAnnouncement.asStateFlow()

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vibratorManager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure {
            tts = null
            isTtsReady = false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = true
            runCatching {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {}
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {}
                })
            }
        }
    }

    /**
     * Synthesizes a melodic high-frequency 2-tone payment soundbox chime (880Hz -> 1320Hz)
     * using raw PCM sine wave via Android AudioTrack.
     */
    fun playTwoToneChime() {
        scope.launch(Dispatchers.Default) {
            try {
                val sampleRate = 44100
                val duration1 = 0.12 // 120 ms
                val duration2 = 0.22 // 220 ms
                val numSamples1 = (duration1 * sampleRate).toInt()
                val numSamples2 = (duration2 * sampleRate).toInt()
                val totalSamples = numSamples1 + numSamples2

                val generatedSnd = ShortArray(totalSamples)

                // Tone 1: 880 Hz (A5)
                val freqOfTone1 = 880.0
                for (i in 0 until numSamples1) {
                    val envelope = if (i < 200) (i / 200.0) else (1.0 - (i.toDouble() / numSamples1) * 0.3)
                    val sample = sin(2.0 * Math.PI * i / (sampleRate / freqOfTone1)) * envelope
                    generatedSnd[i] = (sample * 30000).toInt().toShort()
                }

                // Tone 2: 1320 Hz (E6 - perfect fifth higher for bright affirmative ring)
                val freqOfTone2 = 1320.0
                for (i in 0 until numSamples2) {
                    val envelope = if (i < 200) (i / 200.0) else (1.0 - (i.toDouble() / numSamples2))
                    val sample = sin(2.0 * Math.PI * i / (sampleRate / freqOfTone2)) * envelope
                    generatedSnd[numSamples1 + i] = (sample * 32000).toInt().toShort()
                }

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(totalSamples * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(generatedSnd, 0, totalSamples)
                audioTrack.play()
                delay(350)
                audioTrack.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Triggers device haptic vibration pattern [0, 150, 80, 150]
     */
    fun triggerHaptics() {
        try {
            val timings = longArrayOf(0, 150, 80, 150)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amplitudes = intArrayOf(0, 255, 0, 255)
                vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(timings, -1)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Speaks the announcement in any of the 22 supported Indian languages with English digits (0-9).
     */
    fun announcePayment(
        shopName: String,
        amount: Double,
        language: String,
        soundboxEnabled: Boolean
    ) {
        if (!soundboxEnabled) return

        val formattedAmount = if (amount % 1.0 == 0.0) {
            amount.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", amount)
        }
        val langCode = com.MyPay.pos.ui.localization.AppLocalization.resolveCode(language)
        val strings = com.MyPay.pos.ui.localization.AppLocalization.forLanguage(langCode)
        val bannerTitle = strings.soundboxPaymentReceived

        val textToSpeak = when (langCode) {
            "gu" -> "$shopName પર $formattedAmount રૂપિયા સફળતાપૂર્વક મળ્યા!"
            "hi", "mai", "doi", "brx", "sat" -> "$shopName पर $formattedAmount रुपये सफलतापूर्वक प्राप्त हुए!"
            "mr", "kok" -> "$shopName वर $formattedAmount रुपये यशस्वीरित्या प्राप्त झाले!"
            "ta" -> "$shopName கடையில் $formattedAmount ரூபாய் வெற்றிகரமாகப் பெறப்பட்டது!"
            "te" -> "$shopName కు $formattedAmount రూపాయలు విజయవంతంగా అందాయి!"
            "kn" -> "$shopName ಗೆ $formattedAmount ರೂಪಾಯಿಗಳು ಯಶಸ್ವಿಯಾಗಿ ಬಂದಿವೆ!"
            "ml" -> "$shopName ലേക്ക് $formattedAmount രൂപ വിജയകരമായി ലഭിച്ചു!"
            "bn", "as", "mni" -> "$shopName-এ $formattedAmount টাকা সফলভাবে পাওয়া গেছে!"
            "pa" -> "$shopName ਉੱਤੇ $formattedAmount ਰੁਪਏ ਸਫਲਤਾਪੂਰਵਕ ਪ੍ਰਾਪਤ ਹੋਏ!"
            "or" -> "$shopName ରେ $formattedAmount ଟଙ୍କା ସଫଳତାର ସହ ମିଳିଲା!"
            "ur", "sd" -> "$shopName پر $formattedAmount روپے کامیابی سے موصول ہوئے!"
            "ne" -> "$shopName मा $formattedAmount रुपैयाँ सफलतापूर्वक प्राप्त भयो!"
            "sa" -> "$shopName मध्ये $formattedAmount रूप्यकाणि सफलतापूर्वकं प्राप्तानि!"
            else -> "Received $formattedAmount rupees successfully on $shopName!"
        }

        speakWithChime(bannerTitle, textToSpeak, langCode)
    }

    /**
     * Speaks debit / payment outgoing announcement (Money Transaction).
     */
    fun announceDebit(
        shopName: String,
        amount: Double,
        language: String,
        soundboxEnabled: Boolean
    ) {
        if (!soundboxEnabled) return

        val formattedAmount = if (amount % 1.0 == 0.0) {
            amount.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", amount)
        }
        val langCode = com.MyPay.pos.ui.localization.AppLocalization.resolveCode(language)
        val strings = com.MyPay.pos.ui.localization.AppLocalization.forLanguage(langCode)

        val (bannerTitle, textToSpeak) = when (langCode) {
            "gu" -> "ચૂકવણી / ખર્ચ સફળ" to "$shopName માંથી $formattedAmount રૂપિયા ચૂકવાયા!"
            "hi", "mai", "doi", "brx", "sat" -> "भुगतान किया गया" to "$shopName से $formattedAmount रुपये का भुगतान सफलतापूर्वक हुआ!"
            "mr", "kok" -> "पेमेंट पाठवले" to "$shopName मधून $formattedAmount रुपये दिले!"
            "ta" -> "பணம் செலுத்தப்பட்டது" to "$shopName இலிருந்து $formattedAmount ரூபாய் செலுத்தப்பட்டது!"
            "te" -> "చెల్లింపు పూర్తయింది" to "$shopName నుండి $formattedAmount రూపాయలు చెల్లించబడ్డాయి!"
            "kn" -> "ಪಾವತಿ ಮಾಡಲಾಗಿದೆ" to "$shopName ಇಂದ $formattedAmount ರೂಪಾಯಿ ಪಾವತಿಸಲಾಗಿದೆ!"
            "ml" -> "പേയ്‌മെന്റ് അയച്ചു" to "$shopName നിന്ന് $formattedAmount രൂപ നൽകി!"
            "bn", "as", "mni" -> "পেমেন্ট সম্পন্ন" to "$shopName থেকে $formattedAmount টাকা পরিশোধ করা হয়েছে!"
            "pa" -> "ਭੁਗਤਾਨ ਕੀਤਾ ਗਿਆ" to "$shopName ਤੋਂ $formattedAmount ਰੁਪਏ ਦਿੱਤੇ ਗਏ!"
            "or" -> "ପେମେଣ୍ଟ ଦିଆଗଲା" to "$shopName ରୁ $formattedAmount ଟଙ୍କା ଦିଆଗଲା!"
            "ur", "sd" -> "ادائیگی کر دی گئی" to "$shopName سے $formattedAmount روپے ادا کیے گئے!"
            "ne" -> "भुक्तानी गरियो" to "$shopName बाट $formattedAmount रुपैयाँ भुक्तानी भयो!"
            "sa" -> "भुगतानं कृतम्" to "$shopName तः $formattedAmount रूप्यकाणि दत्तानि!"
            else -> "Payment Sent / Debit" to "Paid $formattedAmount rupees successfully from $shopName!"
        }

        speakWithChime(bannerTitle, textToSpeak, langCode)
    }

    fun speakCustom(title: String, message: String, language: String = "ગુજરાતી") {
        speakWithChime(title, message, language)
    }

    private fun speakWithChime(title: String, textToSpeak: String, language: String) {
        // Trigger haptics
        triggerHaptics()

        // Play 2-tone melodic chime
        playTwoToneChime()

        // Show floating Soundbox Banner
        val announcement = SoundboxAnnouncement(title = title, spokenText = textToSpeak)
        _currentAnnouncement.value = announcement

        // Set dismiss timer for floating banner (5 seconds)
        scope.launch {
            delay(5000)
            if (_currentAnnouncement.value == announcement) {
                _currentAnnouncement.value = null
            }
        }

        // Voice speech after chime slight delay (320ms)
        scope.launch(Dispatchers.Main) {
            delay(320)
            speakTts(textToSpeak, language)
        }
    }

    private fun speakTts(text: String, language: String) {
        if (!isTtsReady || tts == null) return

        val langCode = com.MyPay.pos.ui.localization.AppLocalization.resolveCode(language)
        val locale = when (langCode) {
            "en" -> Locale.US
            "hi" -> Locale("hi", "IN")
            "mr" -> Locale("mr", "IN")
            "ta" -> Locale("ta", "IN")
            "te" -> Locale("te", "IN")
            "bn" -> Locale("bn", "IN")
            "pa" -> Locale("pa", "IN")
            "kn" -> Locale("kn", "IN")
            "ml" -> Locale("ml", "IN")
            "or" -> Locale("or", "IN")
            "as" -> Locale("as", "IN")
            "ur" -> Locale("ur", "IN")
            "ne" -> Locale("ne", "NP")
            "sa" -> Locale("sa", "IN")
            "kok" -> Locale("kok", "IN")
            "mai" -> Locale("mai", "IN")
            "sd" -> Locale("sd", "IN")
            "doi" -> Locale("doi", "IN")
            "mni" -> Locale("mni", "IN")
            "brx" -> Locale("brx", "IN")
            "sat" -> Locale("sat", "IN")
            else -> Locale("gu", "IN")
        }

        runCatching {
            val result = tts?.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                val fallbackLocale = if (langCode == "en") Locale.US else Locale("hi", "IN")
                val fallbackResult = tts?.setLanguage(fallbackLocale)
                if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.US)
                }
            }

            tts?.setSpeechRate(0.92f)
            tts?.setPitch(1.05f)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "soundbox_${System.currentTimeMillis()}")
        }
    }

    fun dismissBanner() {
        _currentAnnouncement.value = null
    }

    fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
    }
}
