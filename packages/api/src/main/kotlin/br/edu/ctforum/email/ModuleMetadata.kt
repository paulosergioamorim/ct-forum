package br.edu.ctforum.email

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `email` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["shared"])
interface ModuleMetadata
