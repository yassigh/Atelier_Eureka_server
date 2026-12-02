package tn.esprit.gateway;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.BooleanSpec;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

@RefreshScope
@Configuration
public class DynamicGatewayConfig {

    /**
     * Path to the JSON file that contains the list of routes.
     * The file is loaded from the classpath (src/main/resources).
     */
    @Value("${gateway.routes.file:gateway-routes.json}")
    private String routesFile;

    private final ObjectMapper mapper = new ObjectMapper();

    @Bean
    public RouteLocator dynamicRoutes(RouteLocatorBuilder builder) throws Exception {
        RouteLocatorBuilder.Builder routesBuilder = builder.routes();

        try (InputStream is = getClass().getClassLoader().getResourceAsStream(routesFile)) {
            if (is == null) {
                throw new IllegalStateException("Routes file not found: " + routesFile);
            }
            List<Map<String, Object>> routes = mapper.readValue(is, new TypeReference<List<Map<String, Object>>>() {});

            for (Map<String, Object> r : routes) {
                String id = (String) r.get("id");
                String uri = (String) r.get("uri");
                @SuppressWarnings("unchecked")
                List<String> predicates = (List<String>) r.get("predicates");

                routesBuilder.route(id, spec -> {
                    BooleanSpec booleanSpec = null;
                    for (String p : predicates) {
                        if (p.startsWith("Path=")) {
                            String[] patterns = p.substring("Path=".length()).split(",");
                            booleanSpec = (booleanSpec == null) ? spec.path(patterns) : booleanSpec.and().path(patterns);
                        }
                    }
                    return (booleanSpec != null ? booleanSpec : spec.path("/**")).uri(uri);
                });
            }
        }
        return routesBuilder.build();
    }
}
