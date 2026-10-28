package kg.attractor.sapargo.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
@ConditionalOnProperty(name = "sapargo.assets.versioned", havingValue = "true")
public class StaticAssetsConfig implements WebMvcConfigurer {
    private static final String[] DIRECTORIES = {"css", "js", "vendor", "images", "i18n"};
    private static final Pattern ASSET_LINK = Pattern.compile(
            "(\\b(?:src|href)=[\"'])(/(?:css|js|vendor|images|i18n)/[^\"']+)([\"'])");
    private static final Pattern MODULE_SCRIPT = Pattern.compile(
            "<script\\s+type=\"module\"\\s+src=\"(/js/[^\"]+)\"");
    private static final Pattern MODULE_IMPORT = Pattern.compile(
            "\\b(?:import|export)\\s+(?:[^;]*?\\bfrom\\s*)?[\"'](\\.[^\"']+)[\"']");
    private final String assetPrefix;

    public StaticAssetsConfig() throws IOException, NoSuchAlgorithmException {
        assetPrefix = "/assets/" + contentVersion();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/react/js/**")
                .addResourceLocations("classpath:/static/assets/react/js/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        for (String directory : DIRECTORIES) {
            String location = "classpath:/static/" + directory + "/";
            registry.addResourceHandler(assetPrefix + "/" + directory + "/**")
                    .addResourceLocations(location)
                    .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
            registry.addResourceHandler("/" + directory + "/**")
                    .addResourceLocations(location)
                    .setCacheControl(CacheControl.noCache());
        }
        registry.addResourceHandler("/*.html")
                .addResourceLocations("classpath:/static/")
                .setCacheControl(CacheControl.noStore())
                .resourceChain(true)
                .addTransformer(this::versionHtml);
    }

    private Resource versionHtml(HttpServletRequest request, Resource resource,
                                 ResourceTransformerChain chain) throws IOException {
        Resource original = chain.transform(request, resource);
        String html = original.getContentAsString(StandardCharsets.UTF_8);
        Set<String> modules = new LinkedHashSet<>();
        Matcher scripts = MODULE_SCRIPT.matcher(html);
        while (scripts.find()) collectModules(scripts.group(1), modules);
        StringBuilder preloads = new StringBuilder();
        for (String module : modules) {
            preloads.append("<link rel=\"modulepreload\" href=\"").append(module).append("\">\n");
        }
        html = html.replace("</head>", preloads + "</head>");
        String versioned = ASSET_LINK.matcher(html).replaceAll(match -> Matcher.quoteReplacement(
                match.group(1) + assetPrefix + match.group(2) + match.group(3)));
        return new TransformedResource(original, versioned.getBytes(StandardCharsets.UTF_8));
    }

    private static void collectModules(String path, Set<String> modules) throws IOException {
        if (!path.startsWith("/js/") || !modules.add(path)) return;
        var resource = new ClassPathResource("static" + path);
        Matcher imports = MODULE_IMPORT.matcher(resource.getContentAsString(StandardCharsets.UTF_8));
        while (imports.find()) {
            collectModules(URI.create(path).resolve(imports.group(1)).normalize().toString(), modules);
        }
    }

    private static String contentVersion() throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        var resolver = new PathMatchingResourcePatternResolver();
        for (String directory : DIRECTORIES) {
            if (!new ClassPathResource("static/" + directory + "/").exists()) continue;
            Resource[] resources = resolver.getResources("classpath:/static/" + directory + "/**");
            Arrays.sort(resources, Comparator.comparing(Resource::getDescription));
            for (Resource resource : resources) {
                if (!resource.isReadable() || resource.getURL().toString().endsWith("/")) continue;
                String path = resource.getURL().toString();
                path = path.substring(path.lastIndexOf("/static/") + "/static/".length());
                digest.update(path.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(resource.getContentAsByteArray());
            }
        }
        return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
    }
}
