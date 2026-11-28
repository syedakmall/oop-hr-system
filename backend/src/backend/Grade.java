package backend;

// A grade and its salary band. File line: level,title,minSalary,maxSalary
public record Grade(int level, String title, double minSalary, double maxSalary) {

    public String code() {
        return "G" + level;
    }

    public boolean fits(double salary) {
        return salary >= minSalary && salary <= maxSalary;
    }

    // "RM 4000 to RM 6500"
    public String band() {
        return "RM " + Json.number(minSalary) + " to RM " + Json.number(maxSalary);
    }

    public String toJson() {
        return Json.obj("level", level, "code", code(), "title", title, "minSalary", minSalary, "maxSalary", maxSalary);
    }

    public static Grade fromLine(String line) {
        String[] f = line.split(",", -1);
        return new Grade(Integer.parseInt(f[0].trim().replace("G", "")), Data.unesc(f[1]),
                Double.parseDouble(f[2]), Double.parseDouble(f[3]));
    }
}
