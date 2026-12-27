package org.atypical.carabassa.cli.command;

import org.atypical.carabassa.cli.service.DatasetApiService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ScopeType;
import picocli.CommandLine.Spec;

import java.util.concurrent.Callable;

@Component
@Command(name = "carabassa", mixinStandardHelpOptions = true, versionProvider = CarabassaVersion.class,
        exitCodeListHeading = "Exit codes:%n", exitCodeList = {
        "0:everything went well.", "1:something failed, also when it is only one of the items.", "2:wrong use."},
        subcommands = {
        CreateDatasetCommand.class, ListDatasetCommand.class, UpdateDatasetCommand.class, DeleteDatasetCommand.class,
        UploadDatasetCommand.class, ListItemsCommand.class, ReindexItemsCommand.class, DeleteItemCommand.class,
        ListTagsCommand.class, AddTagCommand.class, DeleteTagCommand.class})
public class CarabassaCommand implements Callable<Integer> {

    @Autowired
    private DatasetApiService datasetApiService;

    @Spec
    private CommandSpec spec;

    @Option(names = {"--token"}, scope = ScopeType.INHERIT, description = "session token or personal token (or set CARABASSA_TOKEN env var)."
            + " To change data, a personal token needs write permission.")
    private void setToken(String token) {
        datasetApiService.setToken(token);
    }

    @Override
    public Integer call() {
        spec.commandLine().usage(System.out);
        return ExitCode.OK;
    }
}
