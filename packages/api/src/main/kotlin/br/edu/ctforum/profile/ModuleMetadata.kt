package br.edu.ctforum.profile

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `profile` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["attachment", "course", "shared"])
interface ModuleMetadata
