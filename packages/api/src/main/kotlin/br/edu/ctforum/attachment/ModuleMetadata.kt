package br.edu.ctforum.attachment

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `attachment` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["shared"])
interface ModuleMetadata
