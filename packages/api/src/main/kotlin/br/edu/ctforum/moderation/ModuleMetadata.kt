package br.edu.ctforum.moderation

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `moderation` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["content", "content::post", "content::comment", "profile", "shared"])
interface ModuleMetadata
