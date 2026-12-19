package br.edu.ctforum.account

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `account` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["attachment", "content", "email", "moderation", "notification", "profile", "shared"])
interface ModuleMetadata
