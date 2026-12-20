import { Card } from './components/Card';
import { Badge } from './components/Badge';

/**
 * The page that builds the components.
 */
export function page(): string {
    const card = <Card title="hello" />;
    return card.render() + Badge("x");
}
