package org.atypical.carabassa.mcp.configuration;

import org.atypical.carabassa.mcp.tool.ToolInterceptor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;

@Configuration
@ComponentScan(basePackages = "org.atypical.carabassa.mcp.tool")
public class McpConfiguration {

    /** Around every tool, so that a new one cannot forget it. */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    public static Advisor toolAdvisor() {
        return new DefaultPointcutAdvisor(AnnotationMatchingPointcut.forMethodAnnotation(McpTool.class),
                new ToolInterceptor());
    }

}
