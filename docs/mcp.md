# MCP server

The backend has an MCP (Model Context Protocol) server at `/mcp`. An AI agent, such as Claude Code, connects to it to use Carabassa. There is nothing else to install.

## Create a token

The agent works as one of the users of Carabassa, with a personal token:

1. Log in and open the Profile page.
2. In "Personal tokens", create a "New token". Give it a name that says who will use it, and choose when it expires. Leave its permission as "Read-only": the tools only read.
3. Copy the token: Carabassa shows it only once.

When the token expires, the server stops accepting it. To stop using it before, revoke it in the same page.

## Connect Claude Code

```bash
claude mcp add --transport http carabassa <url>/mcp --header "Authorization: Bearer <token>"
```

`<url>` is the address where you open Carabassa. When the backend runs without the proxy, as with `run_dev.sh`, it is `http://localhost:8080`.

To share the connection with a project, without writing the token in its files, use a `.mcp.json` that reads it from an environment variable:

```json
{
  "mcpServers": {
    "carabassa": {
      "type": "http",
      "url": "<url>/mcp",
      "headers": {
        "Authorization": "Bearer ${CARABASSA_TOKEN}"
      }
    }
  }
}
```

The first time, Claude Code asks you to approve the server of that file.

Other agents need the same: the address, HTTP as the transport ("Streamable HTTP") and the `Authorization` header. Without a valid token the server answers 401.

## Tools

| Tool | What it does | Parameters |
|---|---|---|
| `list_datasets` | Lists the datasets | `page`, `size` |
| `get_dataset` | Gets a dataset by its identifier | `datasetId` |
| `get_dataset_by_name` | Gets a dataset by its name | `datasetName` |
| `list_items` | Lists or searches the photos and videos of a dataset, the newest first | `datasetId`, `search`, `includeTags`, `page`, `size` |
| `get_item` | Gets an item with all its tags | `datasetId`, `itemId` |
| `get_item_thumbnail` | Shows the thumbnail of an item to the agent, as an image | `datasetId`, `itemId` |
| `item_exists_by_hash` | Says if a file is in the dataset, by its MD5 hash | `datasetId`, `fileHash` |
| `list_items_by_tag` | Lists the items that have a tag, with its value | `datasetId`, `tagName`, `page`, `size` |
| `list_tag_values` | Lists the different values of a tag in a dataset | `datasetId`, `tagName`, `page`, `size` |
| `list_tag_infos` | Lists what is known of each tag: description, alias, type... | `page`, `size` |
| `get_tag_info` | Gets what is known of a tag by its identifier | `tagInfoId` |

A list comes in pages: `{items, page, size, total}`. The first page is 0. A page has 20 elements if the agent does not say how many (50 in `list_tag_values` and `list_tag_infos`), and 100 at most.

## Without authentication

When authentication is disabled (`carabassa.auth.enabled=false`), `/mcp` does not ask for a token either: whoever can reach the server can read with its tools.
