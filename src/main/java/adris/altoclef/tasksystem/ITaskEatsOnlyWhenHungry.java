package adris.altoclef.tasksystem;

/**
 * Marker for tasks (anywhere in the user task chain) that should not be interrupted by snacking: while one runs,
 * {@link adris.altoclef.chains.FoodChain} eats only when hunger is low, eats just enough, and does not leave to go
 * collect food. Hunting uses it.
 */
public interface ITaskEatsOnlyWhenHungry {
}
