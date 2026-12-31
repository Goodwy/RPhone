package dev.goodwy.rphone

import dev.goodwy.rphone.controller.update.FdroidUpdateManager
import dev.goodwy.rphone.controller.update.UpdateManager
import org.koin.dsl.module

val updateModule = module {
    single<UpdateManager> { FdroidUpdateManager() }
}
