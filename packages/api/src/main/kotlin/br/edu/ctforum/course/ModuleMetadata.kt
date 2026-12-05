package br.edu.ctforum.course

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** The modules `course` may use (AD-050); `ModularityTest` fails on any other. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["shared"])
interface ModuleMetadata
