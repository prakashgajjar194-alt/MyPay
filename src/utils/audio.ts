/**
 * Realistic Soundbox Audio Chime and 22 Indian Languages Announcement Engine
 */
import { INDIAN_22_LANGUAGES, LanguageCode } from '../i18n/languages';

let audioCtx: AudioContext | null = null;

function getAudioContext(): AudioContext {
  if (!audioCtx) {
    const AudioContextClass = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    audioCtx = new AudioContextClass();
  }
  if (audioCtx.state === 'suspended') {
    audioCtx.resume();
  }
  return audioCtx;
}

/**
 * Plays the familiar multi-tone POS Soundbox chime
 */
export function playSoundboxChime(): Promise<void> {
  return new Promise((resolve) => {
    try {
      const ctx = getAudioContext();
      const now = ctx.currentTime;

      // 3 melodic chime notes (C5 -> E5 -> G5)
      const notes = [
        { freq: 523.25, time: 0.0, dur: 0.15 },
        { freq: 659.25, time: 0.14, dur: 0.15 },
        { freq: 783.99, time: 0.28, dur: 0.35 },
      ];

      notes.forEach((note) => {
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();

        osc.type = 'sine';
        osc.frequency.setValueAtTime(note.freq, now + note.time);

        gain.gain.setValueAtTime(0.001, now + note.time);
        gain.gain.exponentialRampToValueAtTime(0.4, now + note.time + 0.02);
        gain.gain.exponentialRampToValueAtTime(0.001, now + note.time + note.dur);

        osc.connect(gain);
        gain.connect(ctx.destination);

        osc.start(now + note.time);
        osc.stop(now + note.time + note.dur + 0.05);
      });

      setTimeout(() => {
        resolve();
      }, 500);
    } catch {
      resolve();
    }
  });
}

/**
 * Announces payment confirmation over Soundbox in the selected Indian language
 * e.g., "શ્રી ગણેશ પ્રોવિઝન પર ૪૫૦ રૂપિયા મળ્યા." or "श्री गणेश प्रोविज़न पर ₹450 प्राप्त हुए"
 */
export function speakPaymentAnnouncement(
  shopName: string,
  amount: number,
  langCode?: LanguageCode | string
) {
  playSoundboxChime().then(() => {
    if ('speechSynthesis' in window) {
      window.speechSynthesis.cancel();

      const langDef =
        INDIAN_22_LANGUAGES.find((l) => l.code === langCode) ||
        INDIAN_22_LANGUAGES[0]; // fallback Gujarati

      const announcementText = langDef.announcementTemplate(shopName, amount);
      const utterance = new SpeechSynthesisUtterance(announcementText);

      const voices = window.speechSynthesis.getVoices();
      // Match voice for language code
      const matchedVoice = voices.find(
        (v) =>
          v.lang.startsWith(langDef.code) ||
          v.lang.toLowerCase().includes(langDef.soundboxVoice.toLowerCase())
      );
      const inVoice = voices.find((v) => v.lang.includes('IN'));

      if (matchedVoice) {
        utterance.voice = matchedVoice;
        utterance.lang = langDef.soundboxVoice;
      } else if (inVoice) {
        utterance.voice = inVoice;
        utterance.lang = inVoice.lang;
      } else {
        utterance.lang = langDef.soundboxVoice;
      }

      utterance.rate = 0.95;
      utterance.pitch = 1.05;
      utterance.volume = 1;

      window.speechSynthesis.speak(utterance);
    }
  });
}

/**
 * Speaks license activation announcement
 */
export function speakLicenseAnnouncement(shopName: string) {
  playSoundboxChime().then(() => {
    if ('speechSynthesis' in window) {
      window.speechSynthesis.cancel();
      const utterance = new SpeechSynthesisUtterance(`${shopName} લાઈસન્સ સક્રિય થયું! ધન્યવાદ.`);
      const voices = window.speechSynthesis.getVoices();
      const guVoice = voices.find((v) => v.lang.startsWith('gu'));
      const hiVoice = voices.find((v) => v.lang.startsWith('hi'));

      if (guVoice) {
        utterance.voice = guVoice;
        utterance.lang = 'gu-IN';
      } else if (hiVoice) {
        utterance.voice = hiVoice;
        utterance.lang = 'hi-IN';
        utterance.text = `${shopName} license safalta purvak active ho gaya hai. Dhanyawad.`;
      } else {
        utterance.text = `${shopName} license activated successfully.`;
      }

      utterance.rate = 0.95;
      window.speechSynthesis.speak(utterance);
    }
  });
}
