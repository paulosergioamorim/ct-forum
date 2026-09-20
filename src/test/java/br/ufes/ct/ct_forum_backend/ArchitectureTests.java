package br.ufes.ct.ct_forum_backend;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

@AnalyzeClasses(packages = "br.ufes.ct.ct_forum_backend", importOptions = DoNotIncludeTests.class)
class ArchitectureTests {

	@ArchTest
	static final ArchRule LAYERS = layeredArchitecture()
			.consideringAllDependencies()
			.layer("Presentation").definedBy("..presentation..", "..error..", "..security..")
			.layer("Application").definedBy("..application..")
			.layer("Persistence").definedBy("..persistence..")
			.layer("Domain").definedBy("..domain..")
			.whereLayer("Presentation").mayNotBeAccessedByAnyLayer()
			.whereLayer("Application").mayOnlyBeAccessedByLayers("Presentation")
			.whereLayer("Persistence").mayOnlyBeAccessedByLayers("Application")
			.whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Persistence");

	@ArchTest
	static final ArchRule SPRING_WEB_ONLY_IN_PRESENTATION = noClasses()
			.that().resideOutsideOfPackages("..presentation..", "..error..", "..security..")
			.should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..");
}
