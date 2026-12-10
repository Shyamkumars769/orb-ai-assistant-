package com.orb.assistant.di

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.orb.assistant.BuildConfig
import com.orb.assistant.agent.AgentLoop
import com.orb.assistant.brain.ApiKeyPool
import com.orb.assistant.brain.BrainHost
import com.orb.assistant.brain.BrainRepository
import com.orb.assistant.data.PrefsAppPolicyStore
import com.orb.assistant.data.PrefsFeatureStore
import com.orb.assistant.data.PrefsMemoryStore
import com.orb.assistant.data.SecureStorage
import com.orb.assistant.dispatcher.CommandDispatcher
import com.orb.assistant.memory.MemoryManager
import com.orb.assistant.memory.MemoryStore
import com.orb.assistant.personality.PersonalityEngine
import com.orb.assistant.security.SecurityContext
import com.orb.assistant.security.app.AppPolicyStore
import com.orb.assistant.security.feature.FeatureStore
import com.orb.assistant.skill.InMemorySkillStore
import com.orb.assistant.skill.SkillLoader
import com.orb.assistant.tools.ToolHandlers
import com.orb.assistant.tools.ToolSchema
import com.orb.assistant.update.GithubReleaseFeed
import com.orb.assistant.update.HttpUpdateDownloader
import com.orb.assistant.update.SelfUpdater
import com.orb.assistant.update.UpdateChecker
import com.orb.assistant.update.UpdateConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun gson(): Gson = Gson()

    /** No logging interceptor on purpose: request bodies and Authorization headers must never hit logcat. */
    @Provides @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton
    fun securePrefs(@ApplicationContext context: Context): SharedPreferences = SecureStorage.open(context)

    @Provides @Singleton
    fun featureStore(prefs: SharedPreferences, gson: Gson): FeatureStore = PrefsFeatureStore(prefs, gson)

    @Provides @Singleton
    fun appPolicyStore(prefs: SharedPreferences, gson: Gson): AppPolicyStore = PrefsAppPolicyStore(prefs, gson)

    @Provides @Singleton
    fun securityContext(features: FeatureStore, policies: AppPolicyStore): SecurityContext =
        SecurityContext(featureStore = features, appPolicyStore = policies)

    @Provides @Singleton
    fun memoryStore(prefs: SharedPreferences, gson: Gson): MemoryStore = PrefsMemoryStore(prefs, gson)

    @Provides @Singleton
    fun memoryManager(store: MemoryStore): MemoryManager = MemoryManager(store)

    @Provides @Singleton
    fun personality(memory: MemoryManager): PersonalityEngine = PersonalityEngine(memoryManager = memory)

    // Skills are in-memory for now: generated skills do not survive a restart (see README status).
    @Provides @Singleton
    fun skillLoader(): SkillLoader = SkillLoader(InMemorySkillStore())

    @Provides @Singleton
    fun apiKeyPool(): ApiKeyPool = ApiKeyPool()

    @Provides @Singleton
    fun brainHost(pool: ApiKeyPool, security: SecurityContext, personality: PersonalityEngine): BrainHost =
        BrainHost(pool, security.featureGate, personality)

    @Provides @Singleton
    fun brainRepository(
        prefs: SharedPreferences, gson: Gson, pool: ApiKeyPool, host: BrainHost,
        client: OkHttpClient, security: SecurityContext
    ): BrainRepository = BrainRepository(prefs, gson, pool, host, client, security)

    @Provides @Singleton
    fun dispatcher(
        @ApplicationContext context: Context,
        security: SecurityContext,
        skills: SkillLoader,
        memory: MemoryManager
    ): CommandDispatcher = CommandDispatcher(security, skills).also {
        ToolHandlers.register(it, context, security, memory)
    }

    @Provides @Singleton
    fun agentLoop(
        repo: BrainRepository,
        dispatcher: CommandDispatcher,
        security: SecurityContext,
        gson: Gson
    ): AgentLoop = AgentLoop(
        brain = repo.host,
        dispatcher = dispatcher,
        security = security,
        parseArgs = { json ->
            gson.fromJson<Map<String, Any?>>(json.ifBlank { "{}" }, object : TypeToken<Map<String, Any?>>() {}.type)
        },
        toolCatalog = { ToolSchema.toOpenAiStyle() }
    )

    @Provides @Singleton
    fun updateConfig(): UpdateConfig = UpdateConfig()

    @Provides @Singleton
    fun selfUpdater(
        @ApplicationContext context: Context,
        client: OkHttpClient,
        config: UpdateConfig
    ): SelfUpdater = SelfUpdater(
        checker = UpdateChecker(GithubReleaseFeed(config, client), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
        downloader = HttpUpdateDownloader(context, client, config),
        config = config
    )
}
