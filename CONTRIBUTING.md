# Server Assembler contributing guidelines

Refer to this when contributing; it can change at any time. These aren't hard rules. They describe how a maintainer thinks about a contribution during design, implementation and review.

Old code doesn't always follow these guidelines. Follow them when you touch old code, but don't reformat legacy code just to match.

> **Status: 0.x.** Nothing is stable yet: the settings in `config/server_assembler/`, stored data and packets may all change between releases. Don't write migration code for old formats. Just keep things working on the current version.

## Scope

Server Assembler is a set of utilities for servers, for Fabric, Forge and NeoForge across Minecraft 1.20.1, 1.21.1 and 26.1.2. To keep the mod maintainable and discoverable, it only takes features that fit that purpose.

**Players must be able to join with a vanilla client.** Nothing may need the mod on the client: no blocks, items, menus or registry entries of our own, no required packets, and no translation keys that a vanilla client would show as they are. What operators see when they do have the mod is an extra, and everything it does must also be possible with commands.

Whether an addition fits is a balance between its
- usefulness,
- complexity,
- inherent necessity for compatibility,
- performance impact,
- continued support by the authors or other interested parties.

Open an issue to discuss whether a feature is in scope before designing or implementing it. Some design choices warrant discussion too, to avoid wasted work.

## Structure of the guidelines

The rest of this document is split into the following categories:

- [**Building and project layout**](#building-and-project-layout): how to build and run the mod, and how the repository is organized.
- [**Multiloader architecture**](#multiloader-architecture): how code is shared across loaders and versions, and the rules that come with it.
- [**General design considerations**](#general-design-considerations): broad guidelines to keep in mind when designing features.
- [**Modules**](#modules): what belongs in which module, and what they offer each other.
- [**Coding rules**](#coding-rules): house rules for all code.
- [**Implementation guidelines**](#implementation-guidelines): guidelines for implementation code.
- [**Mixins**](#mixins): when and how to use mixins.
- [**Documentation**](#documentation): guidelines for KDoc and Javadoc.
- [**Code formatting**](#code-formatting): code formatting standards.
- [**Testing**](#testing): how to verify your changes.
- [**Adding a new Minecraft version or loader**](#adding-a-new-minecraft-version-or-loader): maintainer steps for expanding the version matrix.
- [**Checklist before submitting a pull request**](#checklist-before-submitting-a-pull-request): smaller things to keep in mind when submitting a PR.

## Building and project layout

- **Java 25+ to run Gradle itself** (Stonecutter 0.10 requires it). Compile toolchains (Java 17 for 1.20.1, Java 21 for 1.21.1, Java 25 for 26.1.2) are auto-provisioned by the foojay resolver.
- `./gradlew buildAndCollect` builds every Minecraft version + loader and collects the jars into `build/libs/<mod version>/`, with the single modules in `modules/`.
- `./gradlew :1.21.1-fabric:runServer` / `:1.20.1-forge:runClient` etc. run the game for a given version + loader.

```
settings.gradle.kts          plugins + the Minecraft version and loader combinations
stonecutter.gradle.kts       active version, constants, replacements, publishMods
stonecutter.properties.toml  structured properties: mod.*, deps.*, publish.*, plus per-version and per-loader sections
build.<loader>.gradle.kts    per-loader build scripts
buildSrc/                    what the loaders share: source sets, metadata and jars of the modules
src/<module>/                a module: module.properties, kotlin/, java/ (only mixins), resources/
src/main/                    the bundle, which only nests the modules
versions/<mc>-<loader>/      one Stonecutter subproject per version+loader; generated sources land in
                             versions/<name>/build/generated/stonecutter/...
```

`fabric.mod.json`, `mods.toml`, `neoforge.mods.toml`, `pack.mcmeta` and `*.mixins.json` are generated from `module.properties` and `stonecutter.properties.toml`. **Never add them to `resources/`.**

### Stonecutter

The project is maintained with [Stonecutter](https://stonecutter.kikugie.dev/wiki/): one `src/` tree, preprocessed into a subproject per Minecraft version + loader under `versions/`. `src/` itself is never compiled directly; it's written in the **active version's** comment state (currently `1.21.1-fabric`). Change the active version only via the *Set active project to …* Gradle tasks (group "stonecutter"), never by hand, so the comment state in `src/` always matches. See the [Stonecutter wiki](https://stonecutter.kikugie.dev/wiki/) for the comment syntax, swaps (`/*$ name */`) and structured properties.

## Modules

Each module is a mod of its own that can be installed without the others, except for the modules in its `depends`. The bundle nests all of them. See the [README](README.md#development) for how to add one.

- A feature is a module. Feature modules only depend on `base`, never on each other.
- What two modules need goes in `base`; what only one needs stays there. `translations` knows nothing about the rest and is useful to other mods by itself.
- Every feature module has a setting to disable it, commands, messages in `assets/<id>/lang/`, and a panel (`Panels.register`) if operators would want one.
- Make everything that other modules do not need `internal`.
- Texts for players go through `Messages`, which sends them in the language of the player. Never write one in the code.
- Mark settings that must not leave the server, such as tokens, with `@Secret`.

## Multiloader architecture

- Shared code goes through `base`: `Loader` for what the mod loader knows, `ServerEvents` for events, `Compat.kt` for vanilla methods that differ, `WorldStorage` for data. A feature module should not need conditional blocks for loaders at all, except in its `ModuleEntrypoint`.
- `ModuleEntrypoint` is an object in the package of the module: a `ModInitializer` on Fabric, a `@Mod` object on Forge and NeoForge.
- There is no `expect`/`actual`, which needs Kotlin Multiplatform. Use Stonecutter blocks (`//? if fabric {`).

### Packets

Only `admin` has packets, in `AdminChannel`. Both sides must work without the other having the mod: register them as optional, and check `canReceive` before sending. Clients can send anything, so the server checks the permission of the player for every message, and only does what they could do with commands.

### Version differences

Write the **modern** vanilla name and let the build handle old versions where a plain rename is enough: add it to the string replacements in `stonecutter.gradle.kts`. For the rest, add a function to `Compat.kt` instead of repeating a conditional block.

- 1.20.1 = DFU 6.0.8 (`DataResult.error` returns `Optional<PartialResult>`, use `resultOrPartial`); 1.21.1 = DFU 8.0.16.
- Since 26.1, the data of a player is loaded while their client is being configured, before they are in the player list.

### Client vs server classloading

Never name a client class (`net.minecraft.client.*`) in a common class's fields, signatures or locals: dedicated servers crash at class verification. Client-only code goes in a `client` package and is only called after checking `Loader.isClient`. Classes that use Assembler Core, which is optional, are only called after checking that it is loaded.

## General design considerations

When designing a feature, keep these goals in mind:
- Simplicity: features should be
    - easy to use,
    - hard to misuse, or protected against misuse,
    - reasonably self contained,
    - sufficiently capable, yet not loaded with niche features,
    - not overly abstract.
- Familiarity: reuse or extend existing designs/patterns in the mod or vanilla.
- Extensibility: open for future expansion without needing to break anything.
- Portability across loaders: additions shouldn't be closely coupled with one loader's API; put loader-specific code in `base`.
- Performance: additions should
    - be fast to initialize and execute,
    - have low or zero allocation rate,
    - keep extreme uses in mind (spamming, bulk operations etc.).

Think about what a module offers to others in isolation, without influence from the underlying implementation, the way a regular user of it would see it. This helps find missing coverage, bad return values or parts that could be improved.

## Coding rules

These house rules apply to all code in the mod. Write Kotlin, except for mixins, which are Java: Mixin does not support Kotlin classes. In mixins, annotate what may be null with `@Nullable` (JSpecify).

- **No reflection, except to inspect config classes.** Never use `java.lang.reflect.*` or introspect classes at runtime; pass values explicitly (constructors, data) or use Mojang's `Codec` system. The only allowed `.class` uses are the ones the frameworks require: `@Mixin(TargetClass.class)`, event class tokens passed to a loader's event bus, and `Class<T>` parameters of class-keyed registration APIs.
    - The exception is `ConfigEditor`, which has to read the fields, types and annotations of our config classes to show and change them. Keep that reflection there, inspect only the classes registered with `ModuleConfigs`, and never expose fields marked `@Secret`. The config library of Assembler Core does the same to store them.
- **Mojang codecs for all JSON/NBT (de)serialization.** Use `Codec`/`MapCodec`/`RecordCodecBuilder` with `JsonOps.INSTANCE`/`NbtOps.INSTANCE`; never walk `JsonObject`/`JsonElement` trees manually, never `fromJson`/`toJson` string round-trips, no other JSON libraries. `JsonParser.parseReader/parseString` is allowed only as transport, to obtain the `JsonElement` you immediately hand to `codec.parse(JsonOps.INSTANCE, json)`, and `Gson` only to pretty-print one that a codec produced. When changing the data of offline players, read and write only the entries you change, each with vanilla's codec, so that everything else stays as it is.
- **Nullable types instead of `Optional`.** Express a missing value with `T?`. Where vanilla returns an `Optional`, turn it into `T?` right away.
- **No `!!` without a reason.** Prefer `?:`, `?.let` or an early return. Where a value really cannot be missing, `!!` is fine if that is obvious from the line or explained.
- **Take care with values from Java.** Kotlin does not check whether Minecraft and the loaders return `null`. Declare the type as `T?` wherever they may.
- **Objects and top-level functions instead of utility classes.** Prefer extension functions for what belongs to a vanilla class.
- **No unnamed boolean flags.** Callers can't tell what a bare `true` means, so always name the argument: `success(text, broadcast = true)`. If the parameter makes a method do something else entirely, use two well-named methods or an enum.
- **No inline fully-qualified names.** Always add an `import` and use the simple name in signatures, bodies, casts, `is`, generics. Exceptions: when two types share a simple name, qualify only the clashing one; and `[references]` in KDoc may be fully qualified when the class isn't imported (don't add an import just to make a link resolve).
- **Readable variable names.** Names must be understandable regardless of context: `packet`, not `p`; `graphics`, not `g`. Well-known modding abbreviations are fine: `mc`, `ctx`, `buf`, `id`, `pos`, coordinates `x`/`y`/`z`/`w`/`h`/`u`/`v` in GUI and math code, catch parameter `e`, loop counters `i`/`j`/`k` in tiny obvious loops, single-letter generic type parameters.
- **Prefer method references over forwarding lambdas.** If a lambda only forwards its arguments unchanged, use a method reference; use a lambda only when it transforms, filters, captures or wraps the arguments.

## Implementation guidelines

### Simplicity

- Prefer simple code that's easy to debug and reason about over the shortest possible implementation.
- Limited duplication can be better than indirection, unless the code is complex or used several times.
- Indirections (lambda methods, method splitting, recursion, complex class hierarchies) can make code harder to read; weigh them against their benefits.
- Functional interfaces should be designed for maximal readability and only used when necessary: ask for concrete objects, don't include superfluous methods, and consider having the user implement a larger interface as a class.
- The overall complexity of a module shouldn't be ignored in favor of the simplicity of each individual piece, and vice versa.

### Code quality

- Strongly validate inputs to detect misuse. Throw in the first method that can reasonably detect misuse; use `require` and `check`.
- Use the weakest suitable interface or class when exposing anything without harming expected uses, but prefer `Collection` over `Iterable`.
- Non-trivial reused (directly or derived) inline constants should be moved to `const val`.
- Don't introduce new compiler warnings.

### Thread safety

Almost everything runs on the server thread. The Discord bot uses coroutines, and in singleplayer there is the render thread, so code dealing with shared state needs to consider thread safety on a case-by-case basis:

- A registry shared between the render and server threads may wish to use locking for infrequent accesses, or a copy-on-write strategy for lock-free reads and thread-safe writes.
- Lazily initialized caches accessed from multiple threads require `volatile` (or `@Volatile`) and only one volatile read:
```kotlin
@Volatile
private var cachedStuff: Stuff? = null

private fun stuff(): Stuff = cachedStuff ?: compute().also { cachedStuff = it }
```
- Use coroutines (`kotlinx-coroutines`, which the Kotlin loader mods bring along) instead of threads for anything that waits. Cancel their scope when the server stops, and never swallow a `CancellationException`.
- Never wait for the network or a file on the server thread. Go back to it with `server.execute` before touching the game.
- Read-only access from multiple threads does not need synchronization.

## Mixins

When a feature needs to touch vanilla code, decide in this order:

1. **Loader/platform API first**: if Fabric API events/registries/networking or the NeoForge/Forge equivalents can do it, use those instead of a mixin. Put what they share in `base` (see [multiloader architecture](#multiloader-architecture)).
2. **Subclass**: if your code creates (or can create) the object itself, prefer a plain subclass; no mixin at all.
3. **MixinExtras**: if a mixin is truly needed, wrap or modify **one** call or value (`@WrapOperation`, `@WrapWithCondition`, `@ModifyExpressionValue`, `@ModifyReturnValue`, `@ModifyReceiver`, `@ModifyArg`, `@ModifyArgs`, `@ModifyConstant`, `@Local`) instead of `@Inject` + `ci.cancel()` at `HEAD`/`TAIL`/`RETURN`. See the [MixinExtras wiki](https://github.com/LlamaLad7/MixinExtras/wiki).

Targeting and house style:

- The house style for pinpointing a call is MixinExtras' `@Expression`/`@Definition` + `@At("MIXINEXTRAS:EXPRESSION")`. Keep expressions free of constant literals (they are parsed as signed ints and can silently fail to match); use `?` wildcards for arguments that don't matter and check the value inside the handler. Never use `@ModifyConstant` to match a constant by value (a vanilla shade change silently disables it); wrap the call site instead. Remember `@WrapWithCondition` can only target logically void instructions (void method invocations, field assignments); to veto a branch, use `@ModifyExpressionValue` on the value feeding the jump.
- Mixin visibility and naming:

|            | Accessors          | Mixin                                                                      |
|------------|--------------------|----------------------------------------------------------------------------|
| Naming     | **Target**Accessor | **Target**Mixin (may include a `Client`/`Server` prefix if needed)         |
| Visibility | public             | package-private*                                                           |

\* A mixin may be public if a subclass extends a super mixin in a different package.

- Keep mixins small, and prefix injected members with the mod id: `server_assembler$...`.
- List mixins in `mixins=` in `module.properties`; the `*.mixins.json` file is generated from it. They go in the `mixin` package of the module.
- MixinExtras comes with Fabric Loader and NeoForge. On Forge, `translations` bundles it.

## Documentation

- Every class that other modules or mods use should carry a KDoc comment explaining its purpose and referencing related classes. Example code in the primary class of any major feature should outline the use as pseudocode with a checklist of the process, written for developers that know Kotlin and the basics of the Minecraft codebase.
- A brief description belongs in the 1st paragraph, further paragraphs separated by blank lines. That of methods follows after another blank line, with the appropriate `@param`/`@return`/`@throws` tags. All accessible members should be described.
- Good documentation doesn't only explain what something is, but (as appropriate) why it exists, the intended use cases, what it is not suitable for, and semantics to keep in mind. Tricky implementation details deserve a few comments.
- Direct references to classes or members should use `[Name]`; unspecific further reading may use `@see`.
- Deprecated elements should name the replacement in `@Deprecated`, with `ReplaceWith` where possible.

## Code formatting

Kotlin code follows the official [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) (`kotlin.code.style=official`), and mixins look like the rest of the codebase. Besides those:

- 4 spaces per indentation level, also for continued lines.
- No blank lines at the start or end of a block.
- Line length usually below 120 columns, sometimes more if beneficial for readability.
- Prefer expression bodies for functions that only return something.
- Prefer immutable values (`val`, read-only collections).
- `if`/`else` as an expression should be short, else use blocks.
- Trailing commas in lists that span several lines.

## Testing

Verify your changes before submitting:

- Run the game in the dev environment for each affected version + loader, e.g. `./gradlew :1.21.1-fabric:runServer`. Join with a **vanilla client** and in a second language: no translation keys may show up.
- `./gradlew buildAndCollect` must pass.
- If something can be checked automatically (commands present, data round-trips), prefer an automatically failing check (throw an `AssertionError` saying what wasn't met) over a manual one.
- Test a module without the others, with only those it depends on.
- Test changes to the screens at different window sizes and GUI scales, with an operator and with the mod missing on either side.

## Adding a new Minecraft version or loader

1. `settings.gradle.kts`: add `match("1.x.y", "fabric", ...)`, which creates the `versions/1.x.y-<loader>` subprojects with `build.<loader>.gradle.kts`.
2. `stonecutter.properties.toml`: add a `["1.x.y"]` section (`mod.mc_releases`) and a `[<loader>."1.x.y"]` section (`mod.mc_compat`, `deps.*`).
3. Build with `./gradlew :1.x.y-<loader>:build`.

## Checklist before submitting a pull request

- `./gradlew buildAndCollect` passes.
- You tested in the dev environment (dedicated server and vanilla client) for the affected version + loader combinations, and described how you tested in the PR body.
- New code follows the [coding rules](#coding-rules), [mixins](#mixins) and [formatting](#code-formatting) sections; the diff is focused: no bulk reformatting of legacy code, no unrelated changes.
- New texts are in `en_us.json`, and in the other languages you speak.
