package dev.goodwy.rphone

import dev.goodwy.rphone.controller.update.GithubUpdateManager
import dev.goodwy.rphone.controller.update.UpdateManager
import org.koin.dsl.module

val updateModule = module {
    single<UpdateManager> { GithubUpdateManager(get()) }
}
