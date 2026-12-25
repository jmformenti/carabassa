# Live e2e checks

The app runs in development mode on the runner, with the `test` dataset loaded.
The URL, the user and the dataset are given in the environment.

## Always check

1. Log in with the given user.
2. Open `/dataset/test` and see the items with their thumbnails.
3. Search `type:V`: 1 item, the video. Clear the search: all the items again.
4. Open an item and see its image and its information.
5. No errors in the browser console during these steps.

## Then

- **Check what the pull request changes,** through the screens it affects.
- **If it changes how something looks,** check it also at 390 px wide.
- **If it changes nothing a user can see,** the list above is enough.

## Not a failure

- "Ask" answers "Natural language search failed" with a 502 and a console error,
  because there is no language model on the runner. Do not test its answers.
  The page itself must still load.
- Development-server messages, and warnings about the service worker. The app runs
  in development mode, so do not test its installation (PWA).

## Data

The data is only for this run: creating, changing and deleting items, tags and users
is allowed. Leave the `admin` user and its password as they are.
