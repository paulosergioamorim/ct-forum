package br.edu.ctforum.health

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `health` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = [])
interface ModuleMetadata
