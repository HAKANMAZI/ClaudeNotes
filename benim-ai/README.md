# Benim AI

Android telefonda tamamen cihaz üzerinde (offline) çalışan kişisel yapay zeka asistanı.
MediaPipe LLM Inference + Jetpack Compose.

## Kurulum
1. [releases/BenimAI.apk](releases/BenimAI.apk) dosyasını indirip kur.
2. Bir `.task` modeli indir (Hugging Face'e giriş yap, Gemma'da lisansı kabul et, dosya sayfasında ⬇ düğmesine bas):
   - **Önerilen:** [Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task](https://huggingface.co/litert-community/Gemma3-1B-IT/blob/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task) (555 MB)
   - **Hafif:** [gemma3-270m-it-q8.task](https://huggingface.co/litert-community/gemma-3-270m-it/blob/main/gemma3-270m-it-q8.task) (304 MB)
   - **Güçlü:** [Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task](https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/blob/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task) (1,6 GB)
   - Adında `-web` geçen ve `.litertlm` uzantılı dosyalar çalışmaz.
3. Uygulamada **Model dosyası seç** ile modeli göster. Rehber uygulamada da var: Ayarlar ⚙️ > Model indirme rehberi.

## Derleme
```
./gradlew assembleRelease
```
