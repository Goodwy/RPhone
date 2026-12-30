package dev.goodwy.rphone

import androidx.room.Room
import dev.goodwy.rphone.controller.CallAnalyticsViewModel
import dev.goodwy.rphone.controller.CallLogViewModel
import dev.goodwy.rphone.controller.CallNotificationManager
import dev.goodwy.rphone.controller.CallStateManager
import dev.goodwy.rphone.controller.CallViewModel
import dev.goodwy.rphone.controller.ContactsViewModel
import dev.goodwy.rphone.controller.GetCallerNameUseCase
import dev.goodwy.rphone.controller.MainViewModel
import dev.goodwy.rphone.controller.util.DefaultDispatcherProvider
import dev.goodwy.rphone.controller.util.DispatcherProvider
import dev.goodwy.core.controller.util.PreferenceManagerProvider
import dev.goodwy.rphone.modal.db.RillDatabase
import dev.goodwy.rphone.modal.`interface`.ICallLogRepository
import dev.goodwy.rphone.modal.`interface`.ICallRepository
import dev.goodwy.rphone.modal.`interface`.ICallerRepository
import dev.goodwy.rphone.modal.`interface`.IContactsRepository
import dev.goodwy.rphone.modal.repository.CallLogRepository
import dev.goodwy.rphone.modal.repository.CallRepositoryImpl
import dev.goodwy.rphone.modal.repository.CallerRepositoryImpl
import dev.goodwy.rphone.modal.repository.ContactsRepository
import dev.goodwy.rphone.modal.repository.SpamRepository
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val commonModule = module {
    includes(updateModule)
    single<DispatcherProvider> { DefaultDispatcherProvider() }

    single {
        Room.databaseBuilder(
            androidContext(),
            RillDatabase::class.java,
            "rill_database"
        ).addMigrations(RillDatabase.MIGRATION_1_2)
            .addMigrations(RillDatabase.MIGRATION_2_3)
            .addMigrations(RillDatabase.MIGRATION_3_4)
            .addMigrations(RillDatabase.MIGRATION_4_5)
            .build()
    }
    single { get<RillDatabase>().privateContactDao() }
    single { get<RillDatabase>().trashedContactDao() }
    single { get<RillDatabase>().spamNumberDao() }

    single<IContactsRepository> {
        ContactsRepository(androidContext(), get(), get())
    }
    single<ICallLogRepository> {
        CallLogRepository(androidContext(), androidContext().contentResolver, get(), get())
    }
    single {
        PreferenceManagerProvider.get(androidContext()).also {
            dev.goodwy.rphone.controller.util.CallingCardStore.attach(it)
        }
    }
    single { SpamRepository(androidContext(), get(), get(), get()) }
    // Clean Architecture Wires
    single<ICallerRepository> { CallerRepositoryImpl(get()) }
    single { GetCallerNameUseCase(get()) }
    single { CallStateManager(get()) }
    single { CallNotificationManager(androidContext(), get()) }
    single { dev.goodwy.rphone.controller.sensor.FlashNotificationManager(androidContext(), get()) }
    single<ICallRepository> { CallRepositoryImpl() }

    viewModel { ContactsViewModel(androidApplication(), get(), get(), get()) }
    viewModel { CallLogViewModel(androidApplication(), get(), androidContext().contentResolver, get()) }
    viewModel { CallViewModel(androidApplication(), get(), get()) }
    viewModel { MainViewModel(get()) }
    viewModel { CallAnalyticsViewModel(get(), get()) }
}