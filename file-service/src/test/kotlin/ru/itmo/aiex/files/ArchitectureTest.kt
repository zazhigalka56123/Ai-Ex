package ru.itmo.aiex.files

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import org.junit.jupiter.api.Test

class ArchitectureTest {
    @Test
    fun `ядро не зависит от Spring и адаптеров`() {
        val classes = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("ru.itmo.aiex.files")
        noClasses().that().resideInAnyPackage("..service..", "..entity..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "..repository..", "..controller..", "tools.jackson..")
            .check(classes)
    }
}
