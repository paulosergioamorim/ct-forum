package br.edu.ctforum.docs

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `docs` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["security", "shared"])
interface ModuleMetadata
