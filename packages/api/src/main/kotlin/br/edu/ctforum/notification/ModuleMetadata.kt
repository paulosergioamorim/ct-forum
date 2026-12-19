package br.edu.ctforum.notification

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `notification` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["content", "content::post", "content::comment", "email", "moderation", "profile", "shared"])
interface ModuleMetadata
