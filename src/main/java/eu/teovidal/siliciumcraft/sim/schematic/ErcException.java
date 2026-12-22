package eu.teovidal.siliciumcraft.sim.schematic;

/** Un schéma ne peut pas être converti ou simulé ; le défaut donne sa cause et sa position. */
public class ErcException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient ErcIssue issue;

    public ErcException(ErcIssue issue) {
        super(issue.toString());
        this.issue = issue;
    }

    public ErcIssue issue() {
        return issue;
    }
}
