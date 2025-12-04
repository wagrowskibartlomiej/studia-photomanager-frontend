# PhotoManager

Jest to aplikacja na Androida do zarządzania zdjęciami. Stanowi interfejs klienta dla serwera do zarządzania zdjęciami.

## Funkcje

*   System rejestracji i logowania użytkowników.
*   Publiczna galeria do przeglądania udostępnionych zdjęć.
*   Prywatne galerie dla poszczególnych użytkowników.
*   Możliwość przesyłania nowych zdjęć.
*   Panel administratora do zarządzania użytkownikami (banowanie/odbanowywanie).

## Użyte technologie

*   **Kotlin**: Główny język programowania.
*   **Biblioteki AndroidX**: Dla podstawowej funkcjonalności i nowoczesnego rozwoju aplikacji na Androida (AppCompat, Core KTX, Activity KTX, ConstraintLayout, Lifecycle).
*   **Google Material Design**: Dla komponentów interfejsu użytkownika.
*   **Ktor**: Jako klient HTTP do wykonywania żądań sieciowych do serwera backendowego.
*   **Kotlinx Serialization**: Do serializacji i deserializacji formatu JSON.
*   **Coil**: Do ładowania i buforowania obrazów.

## Konfiguracja

Połączenie z backendem aplikacji można skonfigurować w pliku `app/src/main/java/com/example/photomanager/Config.kt`. Można tam zmienić stałe `HOST` i `PORT`, aby wskazywały na Twoją instancję serwera.

```kotlin
object AppConfig {
    const val HOST = "10.0.2.2" // Domyślne dla emulatora Androida
    const val PORT = 8080
}
```

## Jak zbudować

1.  Sklonuj repozytorium.
2.  Otwórz projekt w Android Studio.
3.  Poczekaj, aż Gradle zsynchronizuje zależności.
4.  Zbuduj i uruchom aplikację na emulatorze lub urządzeniu fizycznym.
