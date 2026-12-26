package org.atypical.carabassa.cli.util;

import java.util.Scanner;

public class InteractiveCommand {

    /** Only "y" and "yes" confirm: an empty line, or no answer at all, does not. */
    public static boolean doConfirm(String text) {
        System.out.print(text);
        // not closed, because it would close System.in
        Scanner scanner = new Scanner(System.in);
        String answer = scanner.hasNextLine() ? scanner.nextLine().trim() : "";
        return answer.equalsIgnoreCase("y") || answer.equalsIgnoreCase("yes");
    }
}
