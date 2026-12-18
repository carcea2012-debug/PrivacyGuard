# PrivacyGuard

Filtru anti-spionaj pentru ecranul Android: un strat desenat peste toate aplicațiile, prin care atingerile trec normal.

## Funcționalități

- **Grilă / Dungi**: dungi verticale, dungi orizontale, grilă sau plasă de puncte fine, cu grosime și distanță reglabile.
- **Cortină / Focus**: întunecă partea de sus și de jos a ecranului. Banda vizibilă se mută și se redimensionează din aplicație sau cu mânerul de pe ecran.
- **Zonă desenată**: desenezi cu degetul, peste orice aplicație, zona care rămâne vizibilă (dreptunghi sau contur liber), iar restul ecranului se întunecă. Editorul se deschide din aplicație, din butonul creion de pe ecran sau din acțiunea „Desenează zona” a notificării.
- **Întunecare**: strat uniform semi-transparent.
- Opacitate reglabilă între 0% și 90%.
- Serviciu în prim-plan cu notificare persistentă și buton **Oprește**.
- Buton în Setări rapide (Quick Settings Tile).
- Setările se salvează local, în SharedPreferences.

## Cerințe

- Android 8.0 (API 26) sau mai nou
- Android Studio Ladybug (2024.2) sau mai nou, cu JDK 17

## Compilare

### Android Studio

1. Deschide folderul `PrivacyGuard` cu **File → Open**.
2. Așteaptă sincronizarea Gradle.
3. Rulează **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.

APK-ul rezultat este în `app/build/outputs/apk/debug/app-debug.apk`.

### Linie de comandă

```bash
./gradlew assembleDebug
```

### GitHub Actions (fără Android Studio)

1. Creează un repository nou pe GitHub și urcă în el tot conținutul acestui folder, inclusiv folderul `.github`.
2. Deschide tab-ul **Actions**, alege **Build APK** și apasă **Run workflow**. Compilarea pornește și singură la fiecare push.
3. După circa 3–5 minute, APK-ul apare la **Releases → PrivacyGuard (ultima versiune) → PrivacyGuard.apk**. Același fișier este pus și pe ramura `apk`, precum și în secțiunea **Artifacts** a rulării.

## Note tehnice

- **Limita de opacitate pe Android 12+.** Sistemul blochează atingerile care trec printr-un overlay mai opac decât `InputManager.getMaximumObscuringOpacityForTouch()`, care este implicit 80%. Opacitatea se aplică de aceea pe fereastră (`LayoutParams.alpha`) și se limitează automat la 79%. Aplicația îl anunță pe utilizator când se aplică limita.
- **Consum redus de baterie.** Nu există animații sau bucle de redesenare. Modelele sunt o dală bitmap mică, repetată cu `BitmapShader` și desenată cu un singur apel. Opacitatea o compune sistemul, fără ca View-ul să fie redesenat.
- **Tipul serviciului.** Pe Android 14+, serviciul folosește tipul `specialUse`. Pentru publicarea în Google Play, acest tip trebuie justificat în Play Console.
- **Pornirea din Quick Settings.** Dacă Android 14/15 refuză pornirea serviciului din fundal, butonul deschide o activitate invizibilă care pornește filtrul din prim-plan.
