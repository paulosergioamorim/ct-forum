package br.edu.ctforum.content

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `content` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["attachment", "course", "profile", "shared"])
interface ModuleMetadata
