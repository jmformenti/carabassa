package org.atypical.carabassa.mcp.tool;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.atypical.carabassa.core.exception.DatasetBusyException;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.exception.OperationNotAllowedException;
import org.atypical.carabassa.core.model.Permission;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Decides who can use a tool, and what the agent reads when it fails, with the rules of the API. */
public class ToolInterceptor implements MethodInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(ToolInterceptor.class);

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        McpTool annotation = invocation.getMethod().getAnnotation(McpTool.class);
        if (!annotation.annotations().readOnlyHint()) {
            checkCanWrite();
        }
        String tool = annotation.name();
        try {
            return invocation.proceed();
        } catch (EntityNotFoundException | EntityExistsException | OperationNotAllowedException
                | DatasetBusyException | IllegalArgumentException e) {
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

    private void checkCanWrite() {
        Authentication user = SecurityContextHolder.getContext().getAuthentication();
        if (user == null || user instanceof AnonymousAuthenticationToken) {
            throw new ToolException("Write tools need authentication to be enabled.");
        }
        if (user.getAuthorities().stream().noneMatch(granted -> Permission.WRITE.equals(granted.getAuthority()))) {
            throw new ToolException(
                    "This token is read-only. Create one with read and write permission in the Profile page.");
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
