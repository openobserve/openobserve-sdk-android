> **OpenObserve fork.** This project is a fork of the corresponding Datadog SDK,
> distributed under the Apache License 2.0 and modified by OpenObserve, Inc.
> See [`NOTICE`](./NOTICE) for attribution and [`LICENSE`](./LICENSE) for terms.
# Datadog SDK for Android and Android TV

> A client-side Android and Android TV library to interact with Datadog.

## Getting Started

### Log Collection

See the dedicated [Datadog Android Log Collection documentation][1] to learn how to forward logs from your Android or Android TV application to Datadog.

### Real User Monitoring

See the dedicated [Datadog Android RUM Collection documentation][2] to learn how to send RUM data from your Android or Android TV application to Datadog.

## Log Integrations

### Timber

If your existing codebase is using Timber, you can forward all those logs to  Datadog automatically by using the [dedicated library](integrations/dd-sdk-android-timber/README.md).

## RUM Integrations

### Coil

If you use Coil to load images in your application, see Datadog's [dedicated library](integrations/dd-sdk-android-coil/README.md).

### Fresco

If you use Fresco to load images in your application, see Datadog's [dedicated library](integrations/dd-sdk-android-fresco/README.md).

### Glide

If you use Glide to load images in your application, see Datadog's [dedicated library](integrations/dd-sdk-android-glide/README.md).

### Jetpack Compose

If you use Jetpack Compose in your application, see Datadog's [dedicated library](integrations/dd-sdk-android-compose/README.md).

### SQLDelight

If you use SQLDelight in your application, see Datadog's [dedicated library](integrations/dd-sdk-android-sqldelight/README.md).

### RxJava

If you use RxJava in your application, see Datadog's [dedicated library](integrations/dd-sdk-android-rx/README.md).

### Picasso

If you use Picasso, use it with the `OkHttpClient` that's been instrumented with the Datadog SDK for RUM and APM information about network requests made by Picasso.

```kotlin
        val picasso = Picasso.Builder(context)
                .downloader(OkHttp3Downloader(okHttpClient))
                // …
                .build()
        Picasso.setSingletonInstance(picasso)
```

### Retrofit

If you use Retrofit, use it with the `OkHttpClient` that's been instrumented with the Datadog SDK for RUM and APM information about network requests made with Retrofit.

```kotlin
        val retrofitClient = Retrofit.Builder()
                .client(okHttpClient)
                // …
                .build()
```

### Apollo (GraphQL)

If you use Apollo, use it with the `OkHttpClient` that's been instrumented with the Datadog SDK for RUM and APM information about all the queries performed through Apollo client.

```kotlin
        val apolloClient =  ApolloClient.builder()
                 .okHttpClient(okHttpClient)
                 .serverUrl(<APOLLO_SERVER_URL>)
                 .build()
```

### Kotlin Coroutines

If you use Kotlin Coroutines, see Datadog's [dedicated library with extensions for RUM](integrations/dd-sdk-android-rum-coroutines/README.md) and with [extensions for Trace](integrations/dd-sdk-android-trace-coroutines/README.md)

## Running beside the Datadog SDK

The OpenObserve SDK and the official Datadog SDK can be installed in the same app. The names
that were global to the device, the app or the resource merge in both SDKs (listed below) are
distinct, so the manifest merge produces unique ContentProvider authorities and neither SDK
reads, uploads or deletes the other's batches or preferences.

**What was verified.** The merged manifest of an app that depends on both SDKs (OpenObserve SDK
0.2.0 beside `dd-sdk-android` 3.17.0), the unit tests and the compiled constants. Nothing was
installed or run on a device or an emulator.

What is isolated (the names the two SDKs used to share):

| Area | OpenObserve SDK |
| --- | --- |
| ContentProvider authorities | `${applicationId}.provider.openobserve.rum` and `.provider.openobserve.profiling` |
| Batch storage (`cacheDir`, includes NDK crash files and the ANR marker) | `openobserve-<hash>` |
| SharedPreferences | `o2_prefs` (keys `o2_profiling_*`) and `O2.INSIGHT_PREFERENCES` |
| Build-id asset (read by the SDK) | `openobserve.buildId` |
| Thread names | `openobserve-<context>-thread-N` |
| Debug-widget Android resources | `o2_`-prefixed (`layout_o2_insights_*`, `o2_round`, `o2_widget_text`, ...) |
| Packages, native library, WebView bridge, WorkManager names | `com.openobserve.*`, `libopenobserve-ndk.so`, `OpenObserveEventBridge`, `OpenObserveUploadWorker` |

What is still shared, and what to do about it:

- **Logcat tag.** The SDK's internal logger still uses the tag `DD_LOG`
  (`SdkInternalLogger.kt`), so the two SDKs' internal logs cannot be told apart in logcat.
- **Tracer configuration.** The embedded tracer's configuration code names process-global
  `DD_*` environment variables and `dd.*` system properties, but the configuration provider is
  built with no sources (`ConfigProvider.createDefault()`), so the general tracer settings are not
  read from them. Only Azure App Services variables are read, which do not exist on Android.
  This was read from the code, not tested on a device.
- **Not tested on a device** (taken from how the code is written): **trace headers**,
  **native (NDK) crash reports** (the signal handler and its state are process-global, so enable
  the NDK crash feature in only one SDK) and **OkHttp resource timings** (an `OkHttpClient` takes a
  single `eventListenerFactory`, so only one SDK gets the detailed timings per client).
- **Trace headers.** From 0.2.1 this SDK's OkHttp interceptors only write the header styles
  configured for the request's host and no longer delete other styles. A unit test with a
  `MockWebServer` and two interceptors of this SDK on one client (one `TracingHeaderType.OPENOBSERVE`,
  which writes the same `x-<vendor>-*` headers as the other SDK's own style, and one
  `TracingHeaderType.TRACECONTEXT`, in either order) shows both header sets reaching the server.
  The other SDK's released interceptor was not run: from its code, it deletes the styles that are
  not in its own set, so it can remove our `traceparent` and `tracestate` when it runs after ours.
  Add the OpenObserve interceptor last in the chain, so nothing runs after it. If the other
  interceptor must run last, configure it with `TracingHeaderType.TRACECONTEXT` as well as its own
  style, or accept that it removes ours. When both SDKs use `TRACECONTEXT`, the later interceptor's
  `traceparent` and `tracestate` replace the earlier one's, so a request carries one trace. This
  holds for sampled requests. For a request this SDK does not sample, the default
  `TraceContextInjection.SAMPLED` removes the `traceparent` and `tracestate` already on it and
  writes none, so that request carries no `traceparent`; `TraceContextInjection.ALL` replaces them
  with this SDK's not-sampled values. Neither mode removes headers of a style that is not
  configured for the host. Check the headers your server receives.
- **Java crash handler.** Stopping this SDK (`OpenObserve.stopInstance`) no longer removes a crash
  handler that another SDK installed after it.
- **Long tasks.** Android keeps one main-looper message logger per process
  (`Looper.setMessageLogging`), and each SDK installs its own, so the SDK that starts last receives
  the long tasks and the earlier one records none. Start the SDK whose long tasks you need last.
  This SDK does not chain to a logger that was installed before it.
- **Web view tracking.** This SDK registers the page bridge as `OpenObserveEventBridge`. Pages need
  `@openobserve/browser-rum` 0.4.4 or later to find it; earlier versions look for the other SDK's
  bridge name, so their events reach that SDK only (or arrive as a separate web session).
- **Gradle plugins.** The OpenObserve Gradle plugin has not been released yet. When it is, it
  registers the same extension and task names as the Datadog plugin, so apply only one of them per
  module.
- **Build id and symbolication (mapping files).** SDK 0.2.0 reads the build id from the asset
  `openobserve.buildId`. The Datadog Gradle plugin writes `datadog.buildId`, which this SDK no
  longer reads. Beside the Datadog SDK this means: with only the Datadog plugin applied, the
  OpenObserve SDK reports an empty build id, so OpenObserve cannot match a stack trace to its
  mapping file (no de-obfuscation); the Datadog SDK is not affected. Whoever writes
  `openobserve.buildId` (a future OpenObserve Gradle plugin release, or your app's own build step)
  must use exactly that name.
- **Upgrading from 0.1.0.** 0.1.0 stored its batches in `cacheDir/<vendor>-<hash>`, the same
  directory name the other SDK uses, and `<hash>` is the same for the default instance and the
  same site. 0.2.0 and later use `openobserve-<hash>`, so after the update this SDK no longer
  reads the old directory and never sends what 0.1.0 had not uploaded. If the other SDK runs in
  the same app with the same instance name and site, it finds those 0.1.0 batches in its own
  directory and uploads them to its own backend once. The files carry no owner marker, so this SDK cannot
  tell its own from the other SDK's and does not touch the directory. Before updating from 0.1.0,
  let the app go online until the 0.1.0 data is uploaded, or call `OpenObserve.clearAllData()` in
  the last 0.1.0 build. The build-id asset name changed too (previous item).

## Looking up your logs

When you open your console in Datadog, navigate to the [Log Explorer][3]. In the search bar, type `source:android`. This filters your logs to only show the ones coming from Android or Android TV applications.

![Datadog Mobile Logs](docs/images/screenshot_logs.png)

## Looking up your spans

When you open your console in Datadog, navigate to [**APM** > **Services**][4]. In the list of services, you can see all your Android and Android TV applications (by default, the service name matches your application's package name, for example: `com.example.android`). You can access all the traces started from your application.

![Datadog Mobile Logs](docs/images/screenshot_apm.png)

## Looking up your RUM events

When you open your console in Datadog, navigate to the [RUM Explorer][5]. In the side bar, you can select your application and explore Sessions, Views, Actions, Errors, Resources, and Long Tasks.

![Datadog Mobile Logs](docs/images/screenshot_rum.png)

## Troubleshooting

If you encounter any issue when using the Datadog SDK for Android and Android TV, please take a look at 
the [troubleshooting checklist][6], [common problems](docs/advanced_troubleshooting.md), or at
the existing [issues](https://github.com/DataDog/dd-sdk-android/issues?q=is%3Aissue).

<div class="alert alert-warning">
Datadog cannot guarantee the Android and Android TV SDK's performance on Roku devices running with Android OS. If you encounter any issues when using the SDK for these devices, contact <a href="https://docs.datadoghq.com/help/">Datadog Support</a> or open an issue in our GitHub project.
</div>

## Contributing

Pull requests are welcome. First, open an issue to discuss what you would like to change. For more information, read the [Contributing Guide](CONTRIBUTING.md).

## License

[Apache License, v2.0](LICENSE)

[1]: https://docs.datadoghq.com/logs/log_collection/android/?tab=kotlin
[2]: https://docs.datadoghq.com/real_user_monitoring/android/?tab=kotlin
[3]: https://app.datadoghq.com/logs
[4]: https://app.datadoghq.com/apm/services
[5]: https://app.datadoghq.com/rum/explorer
[6]: https://docs.datadoghq.com/real_user_monitoring/mobile_and_tv_monitoring/troubleshooting/android/