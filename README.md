# tabbie-sdk

The public contracts for [Tabbie](https://github.com/Jelatinone/tabbie): distributions, content, catalogs, targets,
and the changes that install them. Modules declare what they add with the SDK's annotations; Tabbie reads those
declarations and carries out what they describe.

> [!IMPORTANT]
> The API is a work in progress. Expect large breaking changes between releases until 0.1.0.

## Installation

The SDK is published to Maven Central. A module puts it on its processor path as well as its compile path, so its
declarations are checked, and its registration index written, while it compiles.

Gradle:

```groovy
dependencies {
  api 'cat.tabbie:tabbie-sdk:0.1.0'
  annotationProcessor 'cat.tabbie:tabbie-sdk:0.1.0'
}
```

Maven:

```xml
<dependency>
  <groupId>cat.tabbie</groupId>
  <artifactId>tabbie-sdk</artifactId>
  <version>0.1.0</version>
</dependency>
```

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <annotationProcessorPaths>
      <path>
        <groupId>cat.tabbie</groupId>
        <artifactId>tabbie-sdk</artifactId>
        <version>0.1.0</version>
      </path>
    </annotationProcessorPaths>
  </configuration>
</plugin>
```

Modular projects add `requires cat.tabbie.sdk;` to their `module-info.java`, and export every package holding a
registered type.

## Requirements

- Java 25 or later.
- Jackson 3 (`tools.jackson.core:jackson-databind`) is the one runtime dependency, and is transitive: the JSON form
  reads documents into Jackson's tree.
- Lombok is used at compile time only; consumers need no Lombok.

## Overview

The SDK knows no game. Each game's module, such as [tabbie-minecraft](https://github.com/Jelatinone/tabbie-minecraft),
registers its distributions, content families and the shapes they lay out, and the registry reads every module's
declarations by the same rules the processors check them by while the module compiles.

The SDK describes work; it never writes to a Cat's files, launches processes, or inspects a machine. Carrying out its
descriptions belongs to the consumer.

| Package | Contents |
|---|---|
| `cat.tabbie.sdk.registry` | Registration, the registry, declarations and the rules that check them |
| `cat.tabbie.sdk.shape` | Shapes: the files and folders a type says something about |
| `cat.tabbie.sdk.moment` | The moments declarations act at: installs, parameter changes and commands |
| `cat.tabbie.sdk.dialogue` | What moments say and hear |
| `cat.tabbie.sdk.metatabbie` | What a Cat keeps and wears: parameters, records, Coats and Collars |
| `cat.tabbie.sdk.distribution` | Runtime families, how they start, stop and hold, and the files their releases carry |
| `cat.tabbie.sdk.content` | Content, and the families it belongs to |
| `cat.tabbie.sdk.target` | Versions, targets and environments, and which targets a declaration applies to |
| `cat.tabbie.sdk.catalog` | Providers, their projects, releases and coordinates |
| `cat.tabbie.sdk.tree` | Places in a tree, their leases and rules, and addresses |
| `cat.tabbie.sdk.form` | Shapes read in a format: text, properties, JSON and archives |
| `cat.tabbie.sdk.revision` | Images (reversible changes), intermediates (deferred work) and the plates they run on |
| `cat.tabbie.sdk.failure` | Why work fails, and the violations and refusals carrying the reason |
| `cat.tabbie.sdk.platform` | Machines, resources such as ports, packages, toolchains and executions |

The annotation processors live in `cat.tabbie.sdk.registry.processor`, which is not exported: they run only in the
compiler.

## Building

```sh
./gradlew build
```

The build formats sources with Spotless, then compiles and generates Javadoc. A Java 25 toolchain is provisioned
automatically if none is installed. The test suite is being rebuilt, so there are no tests for now.

To release, `./gradlew centralBundle` signs one version with GnuPG and zips it for Maven Central into `build/central/`.

## License

Licensed under the [Apache License, Version 2.0](LICENSE.md).
