package br.edu.ctforum.security

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `security` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["account", "profile", "shared"])
interface ModuleMetadata
