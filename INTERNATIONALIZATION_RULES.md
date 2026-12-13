# Internationalization & Localization Rules

Version: 1.0
Status: Mandatory project and release policy
Scope: Source code, repository, applications, plugins, language packs, APIs, documentation and distributed artifacts.

The terms MUST, MUST NOT and SHOULD define project requirements. This policy supplements `PUBLISHING_RULES.md` and applies to new development, pull requests and releases.

## 1. Project language

- English (`en`) MUST be the canonical source language and ultimate fallback for all first-party products.
- English MUST be the default language of public repository documentation, README, contribution guidelines, release notes, issue/PR templates, public technical specifications and package descriptions.
- First-party file and directory names, identifiers, resource keys, configuration keys, API field names, code comments and commit messages MUST use clear English and follow the conventions of the project's technology.
- Use portable ASCII names for newly created technical paths and identifiers where the technology permits. This restriction does not apply to translations, user content, proper names or standards-mandated filenames.
- Turkish and other languages MUST be treated as supported localizations, not as the technical baseline. Existing translations MUST be preserved and improved, not discarded.
- Keep translated documents separately, e.g. `README.tr.md` or `docs/tr/`, and link them from the canonical English README using their native language names. The structure MAY follow ecosystem conventions instead.
- Do not rename external dependencies, standard paths, public package IDs, published APIs or persistent data keys without a compatibility plan. Preserve third-party notices and historical human contributions.
- Do not rewrite published Git history merely to translate old commit messages. Apply the convention prospectively; any necessary history rewrite is a separate owner-approved operation.

## 2. Language identification and matching

- Represent locales with valid BCP 47 tags, e.g. `en`, `tr`, `de`, `pt-BR`, `pt-PT`, `zh-Hans`, `zh-Hant`, `sr-Latn` and `sr-Cyrl`.
- Use standard platform locale APIs and ICU/Unicode CLDR data for normalization, matching, display names, collation and formatting. Do not implement a simplistic country-to-language lookup.
- Distinguish language, script and region. Do not silently treat incompatible scripts as interchangeable.
- Maintain a single authoritative registry of supported UI locales. The picker, platform configuration, resources and package metadata MUST agree with it.
- Advertise only languages that actually have usable translations. A language supported by a model, translation engine or content package does not automatically qualify as a supported application UI language.

## 3. Startup language resolution

The following policy MUST apply on every platform:

1. Use the user's valid, explicit per-app language preference when present, whether set inside the app or through the operating system.
2. In the absence of an explicit preference, or when the user chooses to follow the system, inspect the OS/browser's ordered preferred locale list using the platform's locale APIs.
3. Prefer the best supported locale through standard matching. Consider compatible language, script and region fallbacks, respecting the user's preference order. Never infer language from IP address, GPS, SIM, nationality or physical location.
4. On first launch, if no supported language can be resolved or the system provides no language information, display an offline language-selection screen. Use English as the initial shell and show language names in their own languages.
5. Offer English as the default selection and an obvious way to continue in English. Allow the user to choose another supported locale before proceeding.
6. Store an explicit selection locally, using the platform's supported preference mechanism. Do not repeatedly ask the user to select a language after onboarding.
7. For missing or unusable translated resources, fall back through compatible locale resources to complete English resources; do not show raw keys, blank controls or accidental Turkish fallback.

The user's explicit selection MUST override system changes. In system-following mode, system changes MUST be reflected automatically. If an installed language becomes unavailable, safely resolve another supported locale and notify the user where appropriate. Do not repeatedly restart or block the application.

Examples (assuming the named languages are supported):

| Situation | Expected result |
|---|---|
| Clean install, system `tr-TR` | Turkish automatically |
| Clean install, system `de-DE` | German automatically |
| System `es-MX`, generic Spanish available | Spanish |
| System preferences `fi-FI`, `de-DE`; only German is supported | German |
| No supported system locale, first launch | Language picker with English preselected |
| No system locale information, first launch | Language picker with English preselected |
| System German, user selected Turkish | Turkish |
| Missing localized key | Compatible fallback, ultimately English |

## 4. Language picker and onboarding

- Display every language by its autonym/endonym (its name in its own language and script), regardless of the active UI language. A localized secondary label MAY supplement, but MUST NOT replace, the native name.
- Keep English prominently accessible. Place the system-language option separately, and use a stable, documented sorting rule for the remaining native language names (for example, ICU collation with a fixed sorting locale).
- Use distinct native names for regional/script variants when those variants are actually supported.
- Never use flags as the primary means of identifying a language. A language is not a nationality.
- Make the language screen identifiable even when the surrounding text is unfamiliar: use a globe icon with an accessible label and recognizable language names; make selection and confirmation clear.
- For long lists, search by native name, English name, localized name or locale code. Search MUST support Unicode and sensible case matching.
- Highlight the current selection. Allow preview or immediate application; update any confirmation labels to the selected language where practical.
- Provide a permanent Settings > Language entry, accessible on every supported UI locale. Include a 'System default' option.
- Persist selection across application restarts and updates. Preserve user data, navigation state where possible, and permissions on language change. Do not require reinstallation.
- Use correct text direction, fonts and accessibility labels for each language name, independent of the current UI direction.

Illustrative labels only (do not advertise languages that are not implemented):

| Locale | Display label |
|---|---|
| en | English |
| tr | Türkçe |
| de | Deutsch |
| fr | Français |
| es | Español |
| it | Italiano |
| pt-BR | Português (Brasil) |
| pt-PT | Português (Portugal) |
| ar | العربية |
| fa | فارسی |
| hi | हिन्दी |
| ru | Русский |
| uk | Українська |
| ja | 日本語 |
| ko | 한국어 |
| zh-Hans | 简体中文 |
| zh-Hant | 繁體中文 |
| sr-Latn | Srpski (latinica) |
| sr-Cyrl | Српски (ћирилица) |

## 5. Resource architecture

- Externalize all first-party user-visible text into the platform's localization resources. No hardcoded UI sentences in views, components or business logic.
- Include navigation, settings, onboarding, dialogs, errors, validation, notifications, permission explanations, accessibility descriptions, empty states, offline states, widgets and module/package management.
- Use stable semantic English resource keys (e.g. `settings.language.title`, or framework-equivalent `settings_language_title`). Keys are not displayed to users.
- The English catalog MUST contain every mandatory key. Keep catalogs consistent and detect missing, duplicate, obsolete and malformed entries automatically.
- Do not concatenate fragments of translated sentences or assume word order, gender or plural categories. Use complete messages and named placeholders or framework equivalents with locale-aware plural/selection rules.
- Validate placeholder names, types, formatting, escaping and permitted markup across locales. Do not use arbitrary translation markup as executable code.
- Preserve product names, code samples, proper names and technical identifiers where translation is inappropriate.
- Use a single shared glossary for core concepts and consistent terminology across the application and official modules.
- Keep UI language independent of content language, keyboard, text-to-speech, speech recognition, translation source/target language and AI response language. Follow explicit user choices for those features; do not overwrite them on UI locale changes.

## 6. Unicode, layout and accessibility

- Use UTF-8 for project text resources, with Unicode-safe storage, transport and rendering. Follow required platform encoding conventions when different.
- Support right-to-left layouts for Arabic, Hebrew, Persian and other RTL locales where offered. Use logical start/end instead of hardcoded left/right for directional layouts.
- Handle bidirectional mixed text safely, including paths, numbers, email addresses and language names. Mirror only directional elements that need mirroring; do not reverse logos or media controls blindly.
- Support non-Latin scripts, combining marks, grapheme clusters, complex shaping, diacritics and appropriate font fallbacks. Avoid cutting Unicode strings by byte count or UTF-16 code unit count.
- Test long translations and text expansion, narrow screens, large accessibility font sizes, line wrapping, focus order and screen readers. Do not use fixed text widths that truncate essential controls.
- Avoid embedding translatable text inside images. If unavoidable, provide localized variants and accessible alternatives.
- On web surfaces set valid document/element `lang` and `dir` attributes, and preserve semantic accessible markup.

## 7. Regional formats and stable data

- Use locale-aware formatting for dates, times, numbers, decimals, currencies, quantities, units and sorting. Respect OS or explicit user preferences for region, timezone, calendar, clock and units where appropriate.
- Do not assume that English means United States, USD, US date formats or imperial units. Do not silently convert monetary values merely because the UI language changed.
- Separate machine-readable storage from localized display: use stable ISO 8601/RFC 3339 timestamps with explicit offsets or UTC where appropriate, ISO 4217 currency codes, and locale-independent serialization.
- Preserve original user content and input; accept culturally appropriate input formats and validate unambiguously. Never translate identifiers, hashes, filenames supplied by users or API protocol values.
- Use invariant/ordinal comparisons for technical keys and locale-aware comparisons for user-facing sorting. Test Turkish dotted/dotless I and locale-specific case conversion.

## 8. Offline operation and modular applications

- Core English resources, supported bundled UI translations, locale resolution and the language picker MUST work without network access or account creation.
- If downloadable language packs are supported, identify installed and available packs separately; never activate an incomplete or unavailable pack as a fully supported UI language. Offline fallback remains English.
- Official modules and plugins MUST use the common locale registry, resource and fallback conventions, unless a documented technical constraint requires an adapter.
- Plugin resources SHOULD use namespaced keys to avoid collisions. An extension's missing translations MUST NOT break the host app.
- Version language-pack manifests, validate compatibility and integrity, and use the same stable locale identifiers. Untrusted packs MUST NOT execute arbitrary code.
- A plugin or AI model MAY support a different set of content languages from the host UI; document this distinction clearly.
- Do not transmit locale preferences or user data solely to determine the language.

## 9. Platform integration

- Android: make `res/values/` the complete English baseline; use locale-qualified resource directories for translations. Declare supported app locales consistently, integrate Android 13+ per-app language settings and appropriate AndroidX compatibility APIs on earlier supported versions. Use one authoritative preference mechanism instead of conflicting custom and system storage. Test locale changes, configuration recreation, process death and packaged release resources.
- Web: use browser preferred languages and standard `Intl` APIs where available; preserve explicit choices locally. Respect HTTP language negotiation if applicable without overriding user choices. For localized public pages, use stable URLs and appropriate language metadata.
- iOS, desktop and other platforms: use native localization bundles, locale preference APIs and standard formatting libraries. Apply the same behavior rather than forcing an Android implementation onto other platforms.
- Backend/API/CLI: keep protocol fields, machine-readable errors and stable codes in English or language-neutral form; localize human-readable messages only when appropriate. Keep backward compatibility.
- Use supported APIs appropriate to the project's installed framework and OS targets. Do not introduce unnecessary dependencies.

## 10. Translation quality and governance

- Write clear, concise, idiomatic English source messages. Maintain translator context, glossary, placeholder documentation and terminology rules.
- Machine-assisted translations MAY be used as drafts, but check grammar, meaning, terminology, placeholders, rendering and cultural suitability. Do not present an unverified translation as human-reviewed.
- Safety-critical, medical, emergency, legal and privacy content MUST undergo appropriate qualified review before being advertised as verified or reliable. Block publication of affected unsupported claims/content when review is required but unavailable.
- Define a transparent supported-locale quality threshold. Core UI and mandatory onboarding/settings/error/security messages MUST be complete before a locale is advertised. Document any explicitly accepted noncritical fallback.
- Do not add arbitrary languages merely to increase the advertised language count. Preserve existing support during migration and report deficiencies.
- Provide a documented translation contribution process. Public docs and translation files MUST NOT contain private development prompts, credentials or internal discussions.

## 11. Mandatory localization release checks

Integrate these checks into the existing `verify-release` command and GitHub CI; use a dedicated `verify-i18n` task if helpful. Run lightweight checks locally before commit/push and the complete suite before release.

- [ ] Complete English baseline exists for all mandatory resources.
- [ ] Canonical public documentation and new first-party technical names use English.
- [ ] Locale tags and supported-locale declarations are valid and consistent.
- [ ] Translation keys, plurals, placeholder types, escaping and resource syntax validate.
- [ ] No unintended hardcoded first-party UI strings or Turkish-only fallback remains.
- [ ] Language names remain native and readable in every supported UI locale.
- [ ] First launch selects a supported system language without unnecessary onboarding.
- [ ] Unsupported or unavailable system language triggers first-run language selection with English preselected.
- [ ] Explicit preference persists, overrides the system and can be reset to system mode.
- [ ] Regional/script matching and missing-resource English fallback work.
- [ ] Offline startup, language switching and core localization work without network access.
- [ ] RTL, mixed-direction text, Unicode, long text, font scaling and accessibility tests pass for relevant locales.
- [ ] Dates, numbers, currencies, units and technical identifiers behave correctly in diverse locales.
- [ ] Official modules and bundled resources behave consistently and survive locale changes.
- [ ] Packaged release artifacts contain the expected resources and no private development data.
- [ ] Required translation quality reviews are complete; outstanding limitations are documented.
- [ ] Existing user preferences and data survive upgrades and migration.
- [ ] Build, automated tests and manual checks required for the release pass.

Use PASS, FAIL, NOT VERIFIED or NOT APPLICABLE for each check. Required failed or unverified controls MUST block release until resolved; document legitimate non-applicability. Do not fabricate results or silently bypass checks.

Test at least English, Turkish and other representative supported locales. Include a regional variant, a non-Latin script, RTL where supported, unsupported and unavailable system locale cases, and pseudo-localization/text expansion where available. Tests must use actual supported languages or clearly labeled test fixtures.

## 12. Migration and maintenance

- Inventory all current Turkish-first files, identifiers, documentation, UI messages and locale settings before changing anything.
- Separate first-party technical content from legitimate translations and user data.
- Rename technical files safely and update references, imports, build scripts, links and CI. Use a temporary intermediate name when case-only Git renames require it.
- Preserve API contracts, package identifiers, persistent keys, saved preferences and existing users' data; provide migration or compatibility aliases where needed.
- Establish English as the baseline, migrate existing translations without losing content, and remove conflicting language-resolution paths.
- Verify actual application behavior in a clean install and an upgrade, including airplane mode for offline applications.
- Link this policy from `PUBLISHING_RULES.md` and `CONTRIBUTING.md`. Changes to the mandatory policy require project-owner approval.
- Keep private implementation reports outside the public repository. Provide a private summary of changes, renamed files, supported locales, test evidence, migration effects and remaining limitations.

## References

- BCP 47 language tags: https://www.rfc-editor.org/info/bcp47
- W3C Internationalization: https://www.w3.org/International/
- Unicode CLDR / UTS #35: https://www.unicode.org/reports/tr35/
- Unicode CLDR display names: https://unicode.org/reports/tr35/tr35-general.html
- Android per-app languages: https://developer.android.com/guide/topics/resources/app-languages
- Android locale resolution: https://developer.android.com/guide/topics/resources/multilingual-support
- Android localization: https://developer.android.com/training/basics/supporting-devices/languages

These references inform the implementation; English as the project baseline, mandatory first-run picker behavior and native-name-first presentation are explicit project policy choices.
