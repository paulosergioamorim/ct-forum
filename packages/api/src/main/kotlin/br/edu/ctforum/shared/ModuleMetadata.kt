package br.edu.ctforum.shared

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `shared` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = [])
interface ModuleMetadata
