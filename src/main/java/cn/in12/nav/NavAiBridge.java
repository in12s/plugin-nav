package cn.in12.nav;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import run.halo.aifoundation.AiModelService;
import run.halo.aifoundation.chat.FinishReason;
import run.halo.aifoundation.chat.GenerateTextRequest;
import run.halo.aifoundation.chat.GenerateTextResult;
import run.halo.aifoundation.chat.GenerationTimeouts;
import run.halo.aifoundation.chat.GenerationWarning;
import run.halo.aifoundation.chat.LanguageModel;
import run.halo.aifoundation.chat.LanguageModelUsage;
import run.halo.aifoundation.control.CancellationSource;
import run.halo.aifoundation.exception.AiGenerationCancelledException;
import run.halo.aifoundation.exception.AiGenerationTimeoutException;
import run.halo.aifoundation.exception.DefaultModelNotConfiguredException;
import run.halo.aifoundation.exception.ModelDisabledException;
import run.halo.aifoundation.exception.ModelNotFoundException;
import run.halo.aifoundation.exception.ProviderApiException;
import run.halo.aifoundation.exception.ProviderDisabledException;
import run.halo.aifoundation.exception.StructuredOutputSchemaException;
import run.halo.aifoundation.exception.StructuredOutputTerminationException;
import run.halo.aifoundation.exception.StructuredOutputValidationException;
import run.halo.aifoundation.exception.UnsupportedModelCapabilityException;
import run.halo.aifoundation.schema.OutputSpec;
import run.halo.app.core.extension.Plugin;
import run.halo.app.extension.ConfigMap;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.plugin.extensionpoint.ExtensionGetter;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;

/**
 * {@link NavAiGateway} 的真实实现：唯一直接引用 run.halo.aifoundation.* 类型的类。
 * 仅在检测到 AI Foundation 的 AiModelService 类可加载后，由 {@link NavAiGateways} 反射创建，
 * 因此 AI Foundation 未安装/未启用时本类不会被加载，不会影响插件启动与其它功能。
 * 任何异常在这里映射为带中文可操作提示的 {@link NavAiException}；日志不记录提示词与模型原始输出。
 */
public final class NavAiBridge implements NavAiGateway {

    private static final Logger log = LoggerFactory.getLogger(NavAiBridge.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** AI Foundation 插件名与默认语言模型槽位（其插件配置 ConfigMap 中 defaults 键的 JSON）。 */
    private static final String AI_FOUNDATION_PLUGIN = "ai-foundation";
    private static final String AI_FOUNDATION_CONFIGMAP = "ai-foundation-configmap";
    private static final String DEFAULT_SLOT = "defaults";

    private final ExtensionGetter extensions;
    private final ReactiveExtensionClient client;

    public NavAiBridge(ExtensionGetter extensions) {
        this(extensions, null);
    }

    public NavAiBridge(ExtensionGetter extensions, ReactiveExtensionClient client) {
        this.extensions = extensions;
        this.client = client;
    }

    @Override
    public Mono<Boolean> available() {
        return Mono.defer(() -> extensions.getEnabledExtension(AiModelService.class))
            .hasElement()
            .onErrorReturn(false);
    }

    @Override
    public Mono<Boolean> modelReady() {
        return Mono.defer(() -> extensions.getEnabledExtension(AiModelService.class))
            .flatMap(AiModelService::languageModel)
            .hasElement()
            .onErrorReturn(false);
    }

    @Override
    public Mono<NavAiRawResult> generateText(Spec spec) {
        return Mono.defer(() -> {
                CancellationSource cancellation = new CancellationSource();
                GenerateTextRequest request = GenerateTextRequest.builder()
                    .system(spec.system())
                    .prompt(spec.prompt())
                    .output(OutputSpec.object(spec.schema()))
                    .temperature(spec.temperature())
                    .maxOutputTokens(spec.maxOutputTokens())
                    .maxRetries(spec.maxRetries())
                    .timeouts(GenerationTimeouts.total(spec.timeout()))
                    .cancellationToken(cancellation.token())
                    .build();
                String modelName = spec.modelName() == null ? "" : spec.modelName().trim();
                return extensions.getEnabledExtension(AiModelService.class)
                    .switchIfEmpty(Mono.error(NavAiException.unavailable()))
                    .flatMap(service -> modelName.isEmpty()
                        ? service.languageModel()
                        : service.languageModel(modelName))
                    .flatMap((LanguageModel model) -> model.generateText(request))
                    .map(NavAiBridge::toRaw)
                    .timeout(spec.timeout().plusSeconds(5))
                    .doOnCancel(cancellation::cancel);
            })
            .onErrorMap(NavAiBridge::mapError);
    }

    /**
     * 列出 AI Foundation 中已启用的语言模型，供后台 AI 面板的模型下拉选择。
     * 通过扩展服务实例所在的类加载器反射读取 AiModel / AiProvider 扩展（不直接引用 AI Foundation 内部类型），
     * 再尽力读取默认语言模型槽位标注「默认」；任何读取失败都降级为空列表，不影响 AI 生成本身。
     */
    @Override
    public Mono<List<NavAiModelOption>> models() {
        if (client == null) {
            return Mono.just(List.of());
        }
        return Mono.defer(() -> extensions.getEnabledExtension(AiModelService.class))
            .flatMap(service -> {
                ClassLoader loader = service.getClass().getClassLoader();
                Class<?> modelClass = loadClass(loader, "run.halo.aifoundation.extension.AiModel");
                if (modelClass == null) {
                    return Mono.<List<NavAiModelOption>>just(List.of());
                }
                Class<?> providerClass = loadClass(loader, "run.halo.aifoundation.extension.AiProvider");
                Mono<List<Object>> modelsMono = listAll(modelClass);
                Mono<Map<String, String>> providersMono = providerClass == null
                    ? Mono.just(Map.of())
                    : listAll(providerClass).map(NavAiBridge::providerDisplayNames);
                return Mono.zip(modelsMono, providersMono, defaultLanguageModelName())
                    .map(t -> buildModelOptions(t.getT1(), t.getT2(), t.getT3()));
            })
            .switchIfEmpty(Mono.just(List.<NavAiModelOption>of()))
            .onErrorReturn(List.of());
    }

    private static List<NavAiModelOption> buildModelOptions(
        List<?> models, Map<String, String> providers, String defaultName
    ) {
        List<NavAiModelOption> out = new ArrayList<>();
        for (Object model : models == null ? List.of() : models) {
            Object meta = call(model, "getMetadata");
            String name = str(call(meta, "getName"));
            if (name.isEmpty()) {
                continue;
            }
            Object spec = call(model, "getSpec");
            if (spec == null) {
                continue;
            }
            String type = modelTypeValue(call(spec, "getModelType"));
            if (!"language".equalsIgnoreCase(type)) {
                continue;
            }
            Object enabled = call(spec, "isEnabled");
            if (Boolean.FALSE.equals(enabled)) {
                continue;
            }
            String label = str(call(spec, "getDisplayName"));
            if (label.isEmpty()) {
                label = str(call(spec, "getModelId"));
            }
            if (label.isEmpty()) {
                label = name;
            }
            String providerName = str(call(spec, "getProviderName"));
            String provider = providerName.isEmpty()
                ? ""
                : providers.getOrDefault(providerName, providerName);
            out.add(new NavAiModelOption(name, label, provider, name.equals(defaultName)));
        }
        out.sort(Comparator
            .comparing((NavAiModelOption m) -> !m.isDefault())
            .thenComparing(NavAiModelOption::label, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(NavAiModelOption::name));
        return out;
    }

    private static Map<String, String> providerDisplayNames(List<?> providers) {
        Map<String, String> out = new HashMap<>();
        for (Object provider : providers == null ? List.of() : providers) {
            String name = str(call(call(provider, "getMetadata"), "getName"));
            String display = str(call(call(provider, "getSpec"), "getDisplayName"));
            if (!name.isEmpty() && !display.isEmpty()) {
                out.put(name, display);
            }
        }
        return out;
    }

    /** 反射调用 {@code client.listAll(type, ListOptions.builder().build(), Sort.unsorted())} 并收集为列表。 */
    private Mono<List<Object>> listAll(Class<?> type) {
        try {
            Method m = ReactiveExtensionClient.class.getMethod("listAll", Class.class, ListOptions.class, Sort.class);
            Object result = m.invoke(client, type, ListOptions.builder().build(), Sort.unsorted());
            if (result instanceof Flux<?> flux) {
                @SuppressWarnings("unchecked")
                Flux<Object> cast = (Flux<Object>) flux;
                return cast.collectList().onErrorReturn(List.of());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            log.debug("Nav AI model list unavailable: {}", e.getClass().getSimpleName());
        }
        return Mono.just(List.of());
    }

    /** 读取 AI Foundation 的默认语言模型名（插件配置 ConfigMap 的 defaults 槽位）；读不到返回空串。 */
    private Mono<String> defaultLanguageModelName() {
        return client.fetch(Plugin.class, AI_FOUNDATION_PLUGIN)
            .map(p -> p.getSpec() == null ? "" : str(p.getSpec().getConfigMapName()))
            .defaultIfEmpty("")
            .onErrorReturn("")
            .flatMap(name -> client.fetch(ConfigMap.class, name.isEmpty() ? AI_FOUNDATION_CONFIGMAP : name))
            .map(cm -> {
                Map<String, String> data = cm.getData();
                String raw = data == null ? null : data.get(DEFAULT_SLOT);
                if (raw == null || raw.isBlank()) {
                    return "";
                }
                try {
                    com.fasterxml.jackson.databind.JsonNode node = MAPPER.readTree(raw);
                    com.fasterxml.jackson.databind.JsonNode slot = node.get("languageModelName");
                    return slot == null || slot.isNull() ? "" : slot.asText("");
                } catch (Exception e) {
                    return "";
                }
            })
            .defaultIfEmpty("")
            .onErrorReturn("");
    }

    private static Class<?> loadClass(ClassLoader loader, String name) {
        try {
            return Class.forName(name, false, loader == null ? NavAiBridge.class.getClassLoader() : loader);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static Object call(Object target, String method) {
        if (target == null) {
            return null;
        }
        try {
            Method m = target.getClass().getMethod(method);
            return m.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** ModelType 枚举的取值：优先 getValue()（如 language），否则用枚举名（如 LANGUAGE）。 */
    private static String modelTypeValue(Object modelType) {
        if (modelType == null) {
            return "";
        }
        Object value = call(modelType, "getValue");
        if (value != null && !String.valueOf(value).isBlank()) {
            return String.valueOf(value);
        }
        return String.valueOf(modelType);
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static NavAiRawResult toRaw(GenerateTextResult result) {
        Object output = result.getOutput();
        if (output == null) {
            output = parseJson(result.getOutputText());
        }
        List<String> warnings = new ArrayList<>();
        List<GenerationWarning> rawWarnings = result.getWarnings();
        if (rawWarnings != null) {
            for (GenerationWarning w : rawWarnings) {
                if (w != null && w.getCode() != null && !w.getCode().isBlank()) {
                    warnings.add(w.getCode());
                }
            }
        }
        LanguageModelUsage usage = result.getUsage() != null ? result.getUsage() : result.getTotalUsage();
        int inputTokens = usage != null && usage.getInputTokens() != null ? Math.max(0, usage.getInputTokens()) : 0;
        int outputTokens = usage != null && usage.getOutputTokens() != null ? Math.max(0, usage.getOutputTokens()) : 0;
        FinishReason finishReason = result.getFinishReason();
        String reason = finishReason == null ? "UNKNOWN" : finishReason.name();
        return new NavAiRawResult(output, warnings, inputTokens, outputTokens, reason);
    }

    private static Object parseJson(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstLine = t.indexOf('\n');
            int closing = t.lastIndexOf("```");
            if (firstLine > 0 && closing > firstLine) {
                t = t.substring(firstLine + 1, closing).trim();
            }
        }
        try {
            return MAPPER.readValue(t, new TypeReference<Object>() {});
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 异常 → 中文可操作提示映射（见需求文档 FR4 失败映射表）。只记录异常类型与安全字段，不记录提示词/输出原文。
     */
    static Throwable mapError(Throwable error) {
        Throwable e = Exceptions.unwrap(error);
        if (e instanceof NavAiException nav) {
            return nav;
        }
        NavAiException mapped;
        if (e instanceof AiGenerationCancelledException) {
            mapped = NavAiException.cancelled();
        } else if (e instanceof DefaultModelNotConfiguredException) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-model-not-configured",
                "AI Foundation 尚未配置默认语言模型，请前往 AI Foundation 设置");
        } else if (e instanceof ModelNotFoundException
            || e instanceof ModelDisabledException
            || e instanceof ProviderDisabledException) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-model-unavailable",
                "默认模型或其供应商不可用（已停用/已删除），请检查 AI Foundation 配置");
        } else if (e instanceof UnsupportedModelCapabilityException) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-unsupported",
                "当前模型不支持结构化输出，请在 AI Foundation 中为默认模型选择支持结构化输出的语言模型");
        } else if (e instanceof StructuredOutputTerminationException termination) {
            FinishReason reason = termination.getFinishReason();
            if (reason == FinishReason.LENGTH) {
                mapped = new NavAiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ai-output-truncated",
                    "模型输出被长度上限截断，请减少生成数量后重试，或更换输出上限更大的模型");
            } else {
                mapped = new NavAiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ai-invalid-output",
                    "模型返回的数据不符合要求，请重试；若持续失败请简化描述或更换模型");
            }
            log.warn("Nav AI structured output terminated: finishReason={} validationPath={}",
                reason == null ? "UNKNOWN" : reason.name(), termination.getValidationPath());
        } else if (e instanceof StructuredOutputValidationException validation) {
            mapped = new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-invalid-output",
                "模型返回的数据不符合要求，请重试；若持续失败请简化描述或更换模型");
            log.warn("Nav AI structured output invalid: validationPath={} outputType={}",
                validation.getValidationPath(), validation.getOutputType());
        } else if (e instanceof StructuredOutputSchemaException schema) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-unsupported",
                "当前模型或供应商不支持该结构化输出格式，请更换支持结构化输出的语言模型");
            log.warn("Nav AI structured output schema rejected: validationPath={} outputType={}",
                schema.getValidationPath(), schema.getOutputType());
        } else if (e instanceof AiGenerationTimeoutException || e instanceof TimeoutException) {
            mapped = new NavAiException(
                HttpStatus.GATEWAY_TIMEOUT,
                "ai-timeout",
                "生成超时，请稍后重试或减少生成数量");
        } else if (e instanceof ProviderApiException provider) {
            mapped = new NavAiException(
                HttpStatus.BAD_GATEWAY,
                "ai-provider-error",
                "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
            log.warn("Nav AI provider API error: providerType={} httpStatus={}",
                provider.getProviderType(), provider.getStatusCode());
        } else {
            mapped = new NavAiException(
                HttpStatus.BAD_GATEWAY,
                "ai-failed",
                "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
        }
        log.warn("Nav AI generation failed: type={} code={} httpStatus={}",
            e.getClass().getSimpleName(), mapped.getCode(), mapped.getStatus());
        return mapped;
    }
}
