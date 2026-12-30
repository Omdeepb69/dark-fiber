# Writing content

Everything is text in `app/src/main/assets/content/`. `index.txt` names the files. A page starts with a header, then `---`, then text:

    === lesson quorums
    title: Ask enough of them
    strand: 10
    min: 9
    teaches: quorum
    goal: Choose how many copies must answer.
    ---
    Text with **strong**, *emphasis*, `code`, [a link](doc:cap) and a source {dynamo}.

The kinds are `lesson`, `paper`, `case`, `incident` and `interview`. Ideas are declared in `concepts.txt`, sources in `sources.tsv`.

## Questions

    ::ask quorum
    You write to 2 of 3 and read from 2 of 3. Why does the reader find the newest value?
    + Any two groups of 2 out of 3 share a machine :: Why this is right.
    - The third gets it later :: Why someone might think so, and why not.
    ::

    ::num unit=KB tol=0.03 concept=bdp
    The question.
    = 500
    How to get there.
    ::

    ::card quorum
    A question for later.
    = Its answer.
    ::

Other blocks: `arch`, `seq`, `table`, `math`, `code`, `run`, `note`, `sim`, `task`, `mission`, `write`, `clarify`, `investigate`. Look for one in an existing page and copy it.

## Rules

- A wrong option is a mistake a sensible person could make, about as long as the right one. Its explanation says what is wrong with it.
- Do not refer to an option by its place. The app changes the order.
- Every number about a real system has a source, or is called an example.
- Say whether something is established, a rule of thumb, or disputed.
- Name only what Covise can do today. `covise.tsv` is exported from its code by `tools/export-covise.mts`.

Then run `tools/core.sh ContentTest`. It finds broken links, unknown ideas and sources, code that fails, and unanswerable questions.
