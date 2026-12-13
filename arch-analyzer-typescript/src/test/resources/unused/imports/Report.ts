import { debounce } from 'lodash';
import { formatDate } from 'date-fns';

/**
 * The report of the day.
 *
 * The second import is used by the title below, the first one is not used at
 * all, so it is the one the analyzer is expected to report.
 */
export class Report {
    title(): string {
        return formatDate(new Date());
    }
}
