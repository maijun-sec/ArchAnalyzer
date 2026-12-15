// The sample of the ground truth of the measures.
//
// Every number of this file can be counted by hand, and the test of the
// measures compares the numbers of the tool with them. The file is small on
// purpose: a value that cannot be checked with a pencil is a value that
// cannot be trusted.

class Goods {
public:
    int count;
    int weight;
    int price;

    int total(int shipping) {
        return price + shipping;
    }
};

class Shop {
public:
    int open;

    Shop() : open(0), closed(0) {}

    int price(const Goods& goods, int limit) {
        int result = open;
        if (goods.count > limit) {
            if (goods.weight > 0) {
                result = result + goods.price;
            } else {
                result = result - 1;
            }
        } else {
            result = 0;
        }
        return result;
    }

    void count() {
        closed = closed + 1;
    }

    int getOpen() const {
        return open;
    }

    static int add(int left, int right) {
        return left + right;
    }

private:
    int closed;
};
