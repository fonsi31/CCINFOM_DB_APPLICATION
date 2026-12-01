# Scholarship Application Management (Group 08)

A Java command-line application for managing scholarship programs, offerings, applicants, applications, documents and renewal checks, backed by a MySQL database (`G08_scholapp`).

CCINFOM, 1st Term AY 2026-2027.

---

## Requirements

| Tool | Version |
|---|---|
| JDK | 17 or newer (`java -version` and `javac -version` should both work) |
| MySQL Server | 8.0.16 or newer |
| MySQL Connector/J | included in `lib/mysql-connector-j-26.10.0.jar` |
| Eclipse (optional) | any recent version with Java support |

---

## 1. Create the database

Run **only** `database/data population script.sql`. It creates the database `G08_scholapp`, all 12 tables (including `college`, `agency`, `program_type`, `program_document`, `first_award_program`, `renewal_program`) and the sample data.

> `initial database.sql` and `enhancements.sql` are the older two-step version of the schema, kept for reference. The application needs the refined tables, so do **not** run those two instead of the population script.

**MySQL Workbench:** File > Open SQL Script > select `database/data population script.sql` > Execute (lightning icon).

**Command line** (from the project folder):

```
mysql -u root -p < "database/data population script.sql"
```

The script is for a fresh database only and has no `DROP` statements. To reset to the sample data, drop the database first, then run the script again:

```sql
DROP DATABASE G08_scholapp;
```

---

## 2. Set your connection details (`db.properties`)

The program reads the MySQL URL, user and password from `db.properties` in the **project root** (the folder that contains `src`, `lib` and `database`).

1. Copy `db.properties.example` and name the copy `db.properties`.
2. Fill in your own values:

```properties
db.url=jdbc:mysql://localhost:3306/g08_scholapp
db.user=root
db.password=your_mysql_password
```

- `db.properties` is git-ignored, so your password is never committed. **Never commit it, and never put your password in `db.properties.example`.**
- If you leave `db.password` blank, the program asks for it when it starts.
- **Mac/Linux users:** database names are case-sensitive there. Change the URL to `jdbc:mysql://localhost:3306/G08_scholapp` (capital G) to match the script. On Windows either spelling works.

---

## 3. Run the program

### Option A: Eclipse

1. File > Import > General > Existing Projects into Workspace > select the `CCINFOM_DB_APP` folder.
2. Check the MySQL driver on the build path: right-click the project > Properties > Java Build Path > Libraries.
   - If `mysql-connector-j-26.10.0.jar` shows an error (missing path), remove it.
   - Click **Modulepath** > Add JARs... > select `lib/mysql-connector-j-26.10.0.jar`. Apply and Close.
3. Open `src/main/Main.java` > Run As > Java Application.

The working directory is the project root by default, so `db.properties` is found automatically.

> The Eclipse console can't be cleared, so screens are separated by a line instead. For the real clear-screen behavior, run from a terminal (Option B).

### Option B: Terminal

Always run these commands **from the project root**, otherwise `db.properties` won't be found.

**Windows (Command Prompt):**

```bat
cd path\to\CCINFOM_DB_APP
dir /s /b src\*.java > sources.txt
javac -d bin -cp lib\mysql-connector-j-26.10.0.jar @sources.txt
java -cp "bin;lib\mysql-connector-j-26.10.0.jar" main.Main
```

**Mac / Linux:**

```sh
cd path/to/CCINFOM_DB_APP
javac -d bin -cp lib/mysql-connector-j-26.10.0.jar $(find src -name "*.java")
java -cp "bin:lib/mysql-connector-j-26.10.0.jar" main.Main
```

What each step does:

- `dir /s /b src\*.java > sources.txt` lists every source file into `sources.txt` (git-ignored), because `javac` on Windows can't search folders by itself.
- `javac -d bin ...` compiles everything into the `bin` folder.
- `java -cp "bin;lib\..." main.Main` runs the program with the compiled classes and the MySQL driver. The separator is `;` on Windows and `:` on Mac/Linux.

If you already ran the project in Eclipse, `bin` is already compiled, so you only need the last (`java ...`) line.

---

## Troubleshooting

| Problem | Cause / fix |
|---|---|
| `db.properties not found` or default settings used | You ran it from the wrong folder. `cd` to the project root first. |
| `Access denied for user 'root'@'localhost'` | Wrong password in `db.properties`. |
| `Unknown database 'g08_scholapp'` | The SQL script wasn't run yet, or (Mac/Linux) the name's case doesn't match. See steps 1 and 2. |
| `No suitable driver found` | The connector JAR isn't on the classpath/modulepath. Check the `-cp` value or the Eclipse build path. |
| `Communications link failure` | MySQL Server isn't running, or it uses a port other than 3306. |
| Nothing shows in the Eclipse console | Scroll Lock may be on (console toolbar), or the program is waiting for the password. |

---

## Project structure

```
CCINFOM_DB_APP/
├── database/              SQL scripts (run "data population script.sql")
├── lib/                   MySQL Connector/J driver
├── src/
│   ├── main/              Main.java: entry point and wiring
│   ├── ui/                menus (console input/output only)
│   ├── service/           business rules and validation
│   ├── dao/               SQL queries and transactions
│   ├── model/             data classes
│   ├── enums/             fixed value sets (statuses, types, results)
│   └── util/              DB config, connection, console helpers
├── db.properties.example  template for your own db.properties
└── README.md
```

The layers only call downward: **UI > Service > DAO > MySQL**. Menus never run SQL directly, and DAOs never print or read input.
