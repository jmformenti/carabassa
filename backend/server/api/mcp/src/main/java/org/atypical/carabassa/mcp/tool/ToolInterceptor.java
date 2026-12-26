package org.atypical.carabassa.mcp.tool;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.exception.OperationNotAllowedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;

/** Decides what the agent reads when a tool fails, with the rules of the API. */
public class ToolInterceptor implements MethodInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(ToolInterceptor.class);

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        String tool = invocation.getMethod().getAnnotation(McpTool.class).name();
        try {
            return invocation.proceed();
        } catch (EntityNotFoundException | EntityExistsException | OperationNotAllowedException
                | IllegalArgumentException e) {
            throw new ToolException(e.getMessage());
        } catch (InvalidDataAccessApiUsageException e) {
            boolean ours = e.getCause() instanceof IllegalArgumentException cause && cause.getCause() == null;
            throw new ToolException(ours ? e.getCause().getMessage() : "Invalid request");
        } catch (DataIntegrityViolationException e) {
            logger.warn("Conflict with existing data in the tool {}", tool, e);
            throw new ToolException("The request conflicts with existing data");
        } catch (Exception e) {
            logger.error("Unexpected error in the tool {}", tool, e);
            throw new ToolException("Unexpected error");
        }
    }

    /** The agent reads its message, and also the one of its cause if it had one. */
    private static class ToolException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        ToolException(String message) {
            super(message);
        }

    }

}
