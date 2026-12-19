# Code_Ticklers
COMP 3110 Project

## Requirements

The program compares files with the Unix `diff` command which is based on Myers Diff as well as Levenshtein algorithm, both explained in Ifa's document.

- **Linux / macOS:** `diff` is already installed.
- **Windows:** install GNU DiffUtils:

  ```
  winget install -e --id GnuWin32.DiffUtils
  ```

The program looks for `diff` on your PATH, then in the default GnuWin32 and
Git install folders on Windows. If it is installed somewhere else, add that
folder to your PATH (do not replace the existing PATH) and reopen your terminal.

To verify it works, run `diff.exe --version` from `cmd`. In PowerShell, `diff`
is an alias for `Compare-Object`, so use `diff.exe` instead.

## Build and run

```
javac *.java
java SourceControlSystem <oldFile> <newFile>
```

Example: `java SourceControlSystem old.txt new.txt`
