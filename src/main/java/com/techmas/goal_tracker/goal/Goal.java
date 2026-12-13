package com.techmas.goal_tracker.goal;

// What a goal is: three pieces of data, a way to create one,
// and ways to read and change each piece.
public class Goal {

    // The fields: the data every goal has.
    // "private" means only the code inside this class can touch them directly.
    private Long id;        // its unique identifier: no two goals share one
    private String title;   // what the goal is: "Run a half marathon"
    private String why;     // the reason behind it (optional)

    // The constructor: runs when we write "new Goal(...)".
    // It takes the three values and stores them in the fields.
    public Goal(Long id, String title, String why) {
        this.id = id;
        this.title = title;
        this.why = why;
    }

    // The getters: how other code READS each piece.
    // Spring also uses these to build the JSON it sends back.
    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getWhy() { return why; }

    // The setters: how other code CHANGES a piece.
    // There is no setId on purpose: the id is how we tell goals apart,
    // so it never changes.
    public void setTitle(String title) { this.title = title; }
    public void setWhy(String why) { this.why = why; }
}