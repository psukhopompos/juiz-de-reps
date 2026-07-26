# Juiz de Reps 🎻

App Android (Kotlin) que ouve um rep de instrumento pelo microfone e julga
**LIMPO ✓ / SUJO ✗** em tempo real, com feedback por áudio — mãos livres no
instrumento.

## Como funciona

- `AudioRecord` @ 44.1 kHz mono, janelas de 2048 samples (~46 ms)
- Detecção de onset por piso de ruído adaptativo (EMA fora de rep)
- Por rep: pico de RMS, RMS médio e **sustain** (tempo acima de 35% do pico)
- Veredito: `sustain(s) × rms ≥ 0.0099` → limpo

O limiar não é chute: veio de **65 takes reais de viola caipira** gravados e
rotulados em 22/07/2026 (pares de cordas limpos vs. abafados/trastejados/com
voz). Esse baseline simples separa limpo/sujo com **92.1%** de acerto; os
erros conhecidos são trasteio e voz — mantêm energia e pedem feature
espectral (próxima fase: centroide espectral / HNR).

## Por quê

Protótipo da ideia para o hackathon **AI Glasses Brasil 2026** (Ray-Ban Meta:
câmera+mic in, áudio out, sem display): um coach de prática musical que ouve
cada rep e responde no ouvido, sem o aluno tirar as mãos do instrumento.
Trilha: Educação.

## Build

```sh
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Requisitos: JDK 17, Android SDK 34.
